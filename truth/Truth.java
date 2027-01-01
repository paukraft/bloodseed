import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/**
 * Reads biome layers out of Mojang's own classes. Nothing of the game is reimplemented here: the
 * harness finds the layer classes in the jar by their shape, calls the game's factory, walks from
 * the last layer down to the continents and calls each layer.
 *
 *   Truth chain  VERSION JAR                   print the layers with their classes
 *   Truth golden VERSION JAR OUT EXTRA_OUT     write the golden files
 *   Truth twin   VERSION JAR SEEDS             compare seed S with -7379792620528906219 - S
 *   Truth dump   VERSION JAR SEED LAYER X Z W H
 */
public class Truth {
    static final long TWIN = -7379792620528906219L;

    // ---- What the layers are called -------------------------------------------------------------

    /** Name and salt of each layer, from the continents down. The salt is checked against the game. */
    static final String TO_1_6 =
        "continent=1 zoom:2048=2000 land:2048=1 zoom:1024=2001 land:1024=2 snow:1024=2 zoom:512=2002 "
        + "land:512=3 zoom:256=2003 land:256=4 mushroom:256=5 biome:256=200 zoom:128=1000 zoom:64=1001";
    static final String FROM_1_7 =
        "continent=1 zoom:2048=2000 land:2048=1 zoom:1024=2001 land:1024=2 land:1024b=50 land:1024c=70 "
        + "island:1024=2 snow:1024=2 land:1024d=3 cool:1024=2 heat:1024=2 special:1024=3 zoom:512=2002 "
        + "zoom:256=2003 land:256=4 mushroom:256=5 deepocean:256=4 biome:256=200 zoom:128=1000 zoom:64=1001";

    /** The layers after `zoom:64`, down to single blocks. They go to the extra file. */
    static final String REST_1_0 =
        "zoom:32=1000 land:32=3 shore:32=1000 zoom:16=1001 zoom:8=1002 zoom:4=1003 smooth:4=1000 rivermix:4=100 voronoi:1=10";
    static final String REST_TO_1_6 =
        "hills:64=1000 zoom:32=1000 land:32=3 zoom:16=1001 shore:16=1000 swampriver:16=1000 zoom:8=1002 "
        + "zoom:4=1003 smooth:4=1000 rivermix:4=100 voronoi:1=10";
    static final String REST_FROM_1_7 =
        "edge:64=1000 hills:64=1000 sunflower:64=1001 zoom:32=1000 land:32=3 zoom:16=1001 shore:16=1000 "
        + "zoom:8=1002 zoom:4=1003 smooth:4=1000 rivermix:4=100";

    final int minor;
    final List<String> names = new ArrayList<>();
    final List<Long> salts = new ArrayList<>();
    final int mainCount;

    // ---- What was found in the jar --------------------------------------------------------------

    final List<Class<?>> classes = new ArrayList<>();
    final Class<?> base;      // eager: the layer base class; lazy: the area or area factory interface
    final Method factory;     // static, takes the world seed first
    final Object[] arguments; // the other factory arguments
    final Method read;        // eager: (IIII)[I; lazy: (II)I
    Method initialise, cacheReset, make;
    Constructor<?> dimension;

    Truth(String version, String jar) throws Exception {
        minor = Integer.parseInt(version.split("\\.")[1]);
        name(minor <= 6 ? TO_1_6 : minor >= 14 ? FROM_1_7.replace("zoom:128", "bamboo:256=1001 zoom:128") : FROM_1_7);
        mainCount = names.size();
        name(minor == 0 ? REST_1_0 : minor <= 6 ? REST_TO_1_6
            : REST_FROM_1_7 + (minor >= 13 ? " oceanmix:4=100" : "") + (minor <= 14 ? " voronoi:1=10" : ""));

        ClassLoader loader = new URLClassLoader(new URL[] { new File(jar).toURI().toURL() }, ClassLoader.getPlatformClassLoader());
        try (JarFile file = new JarFile(jar)) {
            for (JarEntry e : Collections.list(file.entries())) {
                String n = e.getName();
                if (!n.endsWith(".class") || n.contains("/") && !n.startsWith("net/minecraft/")) continue;
                try {
                    Class<?> c = Class.forName(n.substring(0, n.length() - 6).replace('/', '.'), false, loader);
                    c.getDeclaredMethods();
                    c.getDeclaredFields();
                    classes.add(c);
                } catch (LinkageError missingLibrary) { /* client classes that need the display library */ }
            }
        }
        if (minor >= 8) bootstrap();

        if (minor <= 12) {
            base = one("layer base class", c -> Modifier.isAbstract(c.getModifiers()) && layerRead(c) != null
                && count(c, long.class) >= 3 && count(c, c) >= 1);
            read = layerRead(base);
            factory = one("layer factory", base, m -> isStatic(m) && m.getReturnType().isArray()
                && m.getReturnType().getComponentType() == base && first(m) == long.class);
            initialise = one("seed method", base, m -> !isStatic(m) && Arrays.equals(m.getParameterTypes(), new Class<?>[] { long.class }));
            Class<?> cache = one("int cache", c -> count(c, List.class) == 4 && Arrays.stream(c.getDeclaredMethods())
                .anyMatch(m -> isStatic(m) && m.getReturnType() == int[].class && Arrays.equals(m.getParameterTypes(), new Class<?>[] { int.class })));
            cacheReset = one("cache reset", cache, m -> isStatic(m) && m.getReturnType() == void.class && m.getParameterCount() == 0);
        } else {
            Class<?> lazy = one("lazy area", c -> !c.isInterface() && c.getInterfaces().length == 1 && isArea(c.getInterfaces()[0])
                && Arrays.stream(c.getDeclaredFields()).anyMatch(f -> f.getType().getName().startsWith("it.unimi.dsi.fastutil.longs.Long2Int")));
            Class<?> area = lazy.getInterfaces()[0];
            read = one("area read", area, m -> true);
            // The factory class is the one that takes a LongFunction which makes contexts.
            Class<?> layers = one("layers class", c -> Arrays.stream(c.getDeclaredMethods()).anyMatch(m -> isStatic(m)
                && first(m) == long.class && last(m) == java.util.function.LongFunction.class));
            factory = one("layer factory", layers, m -> isStatic(m) && Modifier.isPublic(m.getModifiers()) && first(m) == long.class);
            if (minor == 13) { // 1.13 makes one area per read, for a fixed rectangle
                base = one("area factory", c -> c.isInterface() && Arrays.stream(c.getDeclaredMethods()).anyMatch(m -> m.getName().equals("make")));
                make = one("make", base, m -> true);
                dimension = make.getParameterTypes()[0].getDeclaredConstructor(int.class, int.class, int.class, int.class);
                dimension.setAccessible(true);
                make.setAccessible(true);
            } else base = area;
        }
        for (AccessibleObject a : new AccessibleObject[] { read, factory }) a.setAccessible(true);
        if (cacheReset != null) { cacheReset.setAccessible(true); initialise.setAccessible(true); }
        arguments = new Object[factory.getParameterCount()];
        for (int i = 1; i < arguments.length; i++) arguments[i] = defaultArgument(factory.getParameterTypes()[i], i);
    }

    void name(String list) {
        for (String s : list.split(" ")) {
            names.add(s.substring(0, s.indexOf('=')));
            salts.add(Long.parseLong(s.substring(s.indexOf('=') + 1)));
        }
    }

    /** The world options of a plain new world: type "default", no generator options. */
    Object defaultArgument(Class<?> type, int position) throws Exception {
        if (type == String.class) return "";
        if (type == boolean.class) return false; // legacy desert biomes of the "default_1_1" type
        if (type == int.class) return 4;         // biome size and river size
        for (Field f : type.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != type) continue;
            Object value = get(f, null);
            for (Field s : type.getDeclaredFields())
                if (s.getType() == String.class && !Modifier.isStatic(s.getModifiers()) && value != null && "default".equals(get(s, value))) return value;
        }
        if (minor >= 13) { // the settings object is plain, its defaults are those of a new world
            Constructor<?> c = type.getDeclaredConstructor();
            c.setAccessible(true);
            return c.newInstance();
        }
        if (minor != 12) throw new IllegalStateException("no default for " + type);
        return null; // 1.12: no custom settings, the game then uses its defaults
    }

    /** Fills the game's registries, as the server does first. */
    void bootstrap() throws Exception {
        Class<?> c = one("bootstrap", k -> !k.isInterface() && Arrays.stream(k.getDeclaredFields()).anyMatch(f ->
            f.getType() == PrintStream.class && Modifier.isStatic(f.getModifiers())) && count(k, boolean.class) >= 1);
        PrintStream out = System.out, err = System.err;
        // The public steps in the order of their names: from 1.14 on, `a` registers and `c` checks.
        Method[] steps = c.getDeclaredMethods();
        Arrays.sort(steps, Comparator.comparing(Method::getName));
        for (Method m : steps)
            if (isStatic(m) && Modifier.isPublic(m.getModifiers()) && m.getReturnType() == void.class && m.getParameterCount() == 0) m.invoke(null);
        System.setOut(out);
        System.setErr(err);
    }

    // ---- The layers of one world ----------------------------------------------------------------

    /** All layers of a world, continents first, as the game built them. */
    Object[] world(long seed) throws Exception {
        arguments[0] = seed;
        Object result = factory.invoke(null, arguments);
        Object node = result.getClass().isArray() ? Array.get(result, 1) : result;
        if (minor >= 13) node = parent(node);
        ArrayDeque<Object> chain = new ArrayDeque<>();
        for (; node != null; node = parent(node)) chain.addFirst(node);
        Object[] layers = chain.toArray();
        if (layers.length != names.size()) throw new IllegalStateException(layers.length + " layers, expected " + names.size());
        for (int i = 0; i < layers.length; i++) {
            long salt = salts.get(i), mixed = step(step(step(salt, salt), salt), salt);
            long start = step(step(step(seed, mixed), mixed), mixed);
            if (!holds(layers[i], start, 3)) throw new IllegalStateException(names.get(i) + " does not have salt " + salt);
        }
        return layers;
    }

    static long step(long s, long salt) { return s * (s * 6364136223846793005L + 1442695040888963407L) + salt; }

    /** The first layer that `node` reads from: the biome side where rivers or oceans join. */
    Object parent(Object node) throws Exception {
        if (minor <= 12) {
            for (Class<?> c = base; c != null; c = c == node.getClass() ? null : node.getClass())
                for (Field f : c.getDeclaredFields())
                    if (f.getType() == base && get(f, node) != null) return get(f, node);
            return null;
        }
        return captured(node, 3);
    }

    /** Lazy layers are lambdas, their parents are the captured values in argument order. */
    Object captured(Object holder, int depth) throws Exception {
        List<Object> inner = new ArrayList<>();
        for (Field f : fields(holder)) {
            Object v = get(f, holder);
            if (v == null) continue;
            if (base.isInstance(v)) return v;
            if (v.getClass().isSynthetic() || v.getClass().getName().contains("$$Lambda")) inner.add(v);
        }
        for (Object v : inner) { Object found = depth > 0 ? captured(v, depth - 1) : null; if (found != null) return found; }
        return null;
    }

    /** True if the layer, or the context a lazy layer captured, stores this number. */
    boolean holds(Object o, long number, int depth) throws Exception {
        List<Object> inner = new ArrayList<>();
        for (Field f : fields(o)) {
            if (f.getType() == long.class && (long) get(f, o) == number) return true;
            Object v = f.getType().isPrimitive() ? null : get(f, o);
            if (v != null && !base.isInstance(v) && classes.contains(v.getClass()) || v != null && v.getClass().getName().contains("$$Lambda")) inner.add(v);
        }
        for (Object v : inner) if (depth > 0 && holds(v, number, depth - 1)) return true;
        return false;
    }

    static List<Field> fields(Object o) {
        List<Field> all = new ArrayList<>();
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) all.add(f);
        all.sort(Comparator.comparingInt(f -> f.getName().startsWith("arg$") ? Integer.parseInt(f.getName().substring(4)) : 0));
        return all;
    }

    /** Values of one region, row by row. Reads twice, the second time over used buffers. */
    int[] region(Object layer, int x, int z, int w, int h) throws Exception {
        int[] a = readOnce(layer, x, z, w, h);
        if (minor <= 12 && !Arrays.equals(a, readOnce(layer, x, z, w, h))) throw new IllegalStateException("not repeatable: " + layer.getClass() + " " + x + " " + z + " " + w + " " + h);
        return a;
    }

    int[] readOnce(Object layer, int x, int z, int w, int h) throws Exception {
        if (minor <= 12) {
            cacheReset.invoke(null);
            return Arrays.copyOf((int[]) read.invoke(layer, x, z, w, h), w * h);
        }
        int[] out = new int[w * h];
        Object area = make == null ? layer : make.invoke(layer, dimension.newInstance(x, z, w, h));
        int dx = make == null ? x : 0, dz = make == null ? z : 0;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) out[j * w + i] = (int) read.invoke(area, i + dx, j + dz);
        return out;
    }

    // ---- Search by shape ------------------------------------------------------------------------

    interface Test<T> { boolean ok(T t); }
    Class<?> one(String what, Test<Class<?>> t) {
        List<Class<?>> hits = new ArrayList<>();
        for (Class<?> c : classes) if (t.ok(c)) hits.add(c);
        if (hits.size() != 1) throw new IllegalStateException(what + ": " + hits);
        return hits.get(0);
    }
    static Method one(String what, Class<?> c, Test<Method> t) {
        List<Method> hits = new ArrayList<>();
        for (Method m : c.getDeclaredMethods()) if (t.ok(m)) hits.add(m);
        if (hits.size() != 1) throw new IllegalStateException(what + ": " + hits);
        return hits.get(0);
    }
    static boolean isStatic(Method m) { return Modifier.isStatic(m.getModifiers()); }
    static Class<?> first(Method m) { return m.getParameterCount() == 0 ? null : m.getParameterTypes()[0]; }
    static Class<?> last(Method m) { return m.getParameterCount() == 0 ? null : m.getParameterTypes()[m.getParameterCount() - 1]; }
    static long count(Class<?> c, Class<?> type) { return Arrays.stream(c.getDeclaredFields()).filter(f -> f.getType() == type).count(); }
    static boolean isArea(Class<?> c) {
        Method[] m = c.getDeclaredMethods();
        return m.length == 1 && m[0].getReturnType() == int.class && Arrays.equals(m[0].getParameterTypes(), new Class<?>[] { int.class, int.class });
    }
    static Method layerRead(Class<?> c) {
        for (Method m : c.getDeclaredMethods())
            if (Modifier.isAbstract(m.getModifiers()) && m.getReturnType() == int[].class
                && Arrays.equals(m.getParameterTypes(), new Class<?>[] { int.class, int.class, int.class, int.class })) return m;
        return null;
    }
    static Object get(Field f, Object o) throws Exception { f.setAccessible(true); return f.get(o); }

    // ---- Golden cases ---------------------------------------------------------------------------

    /** Regions up to this many cells are written out, larger ones as a hash. */
    static final int RAW = 64;
    static final int CASES = 420;

    static final long[] SEEDS = {
        0, 1, -1, 2, -2, 42, 12345, Long.MIN_VALUE, Long.MIN_VALUE + 1, Long.MAX_VALUE, TWIN, TWIN - 42,
        0xFFFFFFFFL, 0x100000000L, 0xFFFFFFFF00000000L, 0x8000000080000000L, 0x7FFFFFFFL, 0x80000000L, 1L << 24, 1L << 40 };

    /**
     * Case `n` of a layer whose cells are `scale` blocks wide: {x, z, w, h}. From 1.7 to 1.12 the last
     * layer of the game (`voronoi:1`) reads too narrow a parent region for some sizes that are not
     * a multiple of 4 and returns old buffer contents. The game only asks for 1x1 and 16x16 there,
     * so sizes are rounded up.
     */
    static int[] rectangle(Random r, int n, int scale) {
        int[] q = anyRectangle(r, n, scale);
        if (scale == 1) for (int i = 2; i < 4; i++) if (q[i] > 1) q[i] = q[i] + 3 & -4;
        return q;
    }

    static int[] anyRectangle(Random r, int n, int scale) {
        int edge = 30_000_000 / scale; // the world border
        int far = 2 * edge - 400;
        switch (n % 7) {
            case 0: { int w = 1 + r.nextInt(8), h = 1 + r.nextInt(8); return new int[] { r.nextInt(12) - 9, r.nextInt(12) - 9, w, h }; }
            case 1: return new int[] { r.nextInt(far) - edge, r.nextInt(far) - edge, 1 + r.nextInt(8), 1 + r.nextInt(8) };
            case 2: return new int[] { r.nextInt(far) - edge | 1, r.nextInt(far) - edge | 1, 9 + r.nextInt(23), 9 + r.nextInt(23) };
            case 3: return new int[] { -r.nextInt(40), -r.nextInt(40), 40, 33 };
            case 4: return new int[] { r.nextInt(2001) - 1000, r.nextInt(2001) - 1000, 1, 1 };
            case 5: return new int[] { -80 + r.nextInt(3) - 1, -40 + r.nextInt(3) - 1, 160, 80 };
            default: return new int[] { r.nextInt(far) - edge, r.nextInt(far) - edge, 65 + r.nextInt(64), 47 + r.nextInt(32) };
        }
    }

    static int scale(String name) {
        int c = name.indexOf(':');
        return c < 0 ? 4096 : Integer.parseInt(name.substring(c + 1).replaceAll("[a-d]$", ""));
    }

    static long hash(int[] values) {
        long h = 0xcbf29ce484222325L;
        for (int v : values) {
            if (v < 0 || v > 0xFFFF) throw new IllegalStateException("value " + v + " does not fit in 16 bits");
            h = (h ^ (v & 255)) * 0x100000001b3L;
            h = (h ^ (v >> 8)) * 0x100000001b3L;
        }
        return h;
    }

    void golden(String out, int from, int to) throws Exception {
        Random r = new Random(20261231);
        long cells = 0;
        try (PrintWriter p = new PrintWriter(out, StandardCharsets.US_ASCII)) {
            for (int n = 0; n < CASES; n++) {
                // One seed for all layers of a round, so a failing layer shows whether its parents agree.
                long seed = n < 2 * SEEDS.length ? SEEDS[n / 2] : n % 8 == 0 ? r.nextInt() : r.nextLong() ^ (n % 2 == 0 ? 0 : Long.MIN_VALUE);
                Object[] layers = world(seed);
                for (int i = from; i < to; i++) {
                    int[] q = rectangle(r, n, scale(names.get(i)));
                    int[] v = region(layers[i], q[0], q[1], q[2], q[3]);
                    long hash = hash(v); // also checks the range of raw values
                    StringBuilder s = new StringBuilder();
                    s.append(seed).append(' ').append(names.get(i));
                    for (int k : q) s.append(' ').append(k);
                    if (v.length <= RAW) { s.append(" raw"); for (int k : v) s.append(' ').append(k); }
                    else s.append(" fnv ").append(String.format("%016x", hash));
                    p.append(s).append('\n');
                    cells += v.length;
                }
            }
        }
        System.out.println(out + ": " + CASES * (to - from) + " cases, " + cells + " cells");
    }

    void twin(int seeds) throws Exception {
        Random r = new Random(7);
        long[] cells = new long[names.size()], different = new long[names.size()];
        for (int n = 0; n < seeds; n++) {
            long seed = n < SEEDS.length ? SEEDS[n] : r.nextLong();
            Object[] a = world(seed), b = world(TWIN - seed);
            for (int i = 0; i < a.length; i++) {
                int[] q = rectangle(r, n, scale(names.get(i)));
                int[] u = region(a[i], q[0], q[1], q[2], q[3]), v = region(b[i], q[0], q[1], q[2], q[3]);
                for (int k = 0; k < u.length; k++) if (u[k] != v[k]) different[i]++;
                cells[i] += u.length;
            }
        }
        for (int i = 0; i < names.size(); i++) System.out.println(names.get(i) + ": " + cells[i] + " cells, " + different[i] + " different");
    }

    public static void main(String[] a) throws Exception {
        Truth t = new Truth(a[1], a[2]);
        switch (a[0]) {
            case "chain": {
                Object[] layers = t.world(1);
                System.out.println("factory " + t.factory + " with " + Arrays.toString(t.arguments));
                for (int i = 0; i < layers.length; i++)
                    System.out.println(t.names.get(i) + " salt " + t.salts.get(i) + (t.minor <= 12 ? " class " + layers[i].getClass().getName() : ""));
                break;
            }
            case "golden": t.golden(a[3], 0, t.mainCount); t.golden(a[4], t.mainCount, t.names.size()); break;
            case "twin": t.twin(Integer.parseInt(a[3])); break;
            case "dump": {
                int[] q = new int[4];
                for (int i = 0; i < 4; i++) q[i] = Integer.parseInt(a[5 + i]);
                int[] v = t.region(t.world(Long.parseLong(a[3]))[t.names.indexOf(a[4])], q[0], q[1], q[2], q[3]);
                for (int j = 0; j < q[3]; j++) {
                    StringBuilder s = new StringBuilder();
                    for (int i = 0; i < q[2]; i++) s.append(i == 0 ? "" : " ").append(v[j * q[2] + i]);
                    System.out.println(s);
                }
                break;
            }
            default: throw new IllegalArgumentException(a[0]);
        }
    }
}
