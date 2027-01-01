import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;

/**
 * Lets Mojang's own 1.16.5 classes build chunks, one stage at a time. Nothing of the game is written again here: names come
 * from the table that Mojang publishes with the jar, and the game's generator does the work.
 *
 *   Terrain golden JAR MAP OUT           write the golden file
 *   Terrain dump   JAR MAP SEED CX CZ STAGE    print all blocks of a chunk, for finding a wrong one
 *   Terrain biomes JAR MAP               print what each biome says about the ground
 *   Terrain features JAR MAP              print every feature of every biome as JSON, in the order of the game
 *   Terrain bench  JAR MAP [CHUNKS]      nanoseconds for a chunk up to each stage, one thread, best of the rounds after the warm up
 *
 * Stages: noise (stone, water, air), surface (grass, sand, bedrock), carved (caves and ravines), flooded (those under water).
 * Structures are left out: the game bends the ground below villages and outposts.
 */
public class Terrain {
    static final String[] STAGES = { "noise", "surface", "carved", "flooded" };
    static ClassLoader loader;
    /** Mojang's name of a class to the one in the jar, and back for arguments. */
    static final Map<String, String> classes = new HashMap<>();
    static final Map<String, Map<String, List<String>>> members = new HashMap<>();

    static void names(String map) throws IOException {
        Map<String, List<String>> now = null;
        for (String line : Files.readAllLines(Paths.get(map))) {
            if (line.startsWith("#")) continue;
            if (!line.startsWith(" ")) {
                String[] p = line.substring(0, line.length() - 1).split(" -> ");
                classes.put(p[0], p[1]);
                members.put(p[0], now = new HashMap<>());
                continue;
            }
            String[] p = line.trim().split(" -> ");
            String left = p[0].replaceFirst("^\\d+:\\d+:", "");
            String name = left.substring(left.indexOf(' ') + 1);
            now.computeIfAbsent(name, k -> new ArrayList<>()).add(p[1]);
        }
    }

    static Class<?> type(String name) throws Exception {
        switch (name) {
            case "int": return int.class; case "long": return long.class; case "double": return double.class;
            case "boolean": return boolean.class; case "double[]": return double[].class;
        }
        return Class.forName(classes.getOrDefault(name, name), true, loader);
    }

    /** A method by Mojang's name and arguments, such as `a.b.C` and `run(int,long)`. */
    static Method method(String owner, String signature) throws Exception {
        List<String> found = members.get(owner).get(signature);
        if (found == null) throw new NoSuchMethodException(owner + " " + signature);
        String args = signature.substring(signature.indexOf('(') + 1, signature.length() - 1);
        List<Class<?>> types = new ArrayList<>();
        if (!args.isEmpty()) for (String a : args.split(",")) types.add(type(a));
        Method m = type(owner).getDeclaredMethod(found.get(0), types.toArray(new Class<?>[0]));
        m.setAccessible(true);
        return m;
    }

    static Field field(String owner, String name) throws Exception {
        Field f = type(owner).getDeclaredField(members.get(owner).get(name).get(0));
        f.setAccessible(true);
        return f;
    }

    static final String L = "net.minecraft.world.level.", G = L + "levelgen.", C = L + "chunk.", B = L + "biome.";
    static Object biomes, settings, loaded;
    static Method fill, surface, carve, makeBiomes, blockAt, blockKey, biomeKey, obfuscate, blockOf, noiseBiome;
    static Object blockRegistry;
    static sun.misc.Unsafe unsafe;

    static void start() throws Exception {
        method("net.minecraft.server.Bootstrap", "bootStrap()").invoke(null);
        biomes = field("net.minecraft.data.BuiltinRegistries", "BIOME").get(null);
        Object key = field(G + "NoiseGeneratorSettings", "OVERWORLD").get(null);
        Object all = field("net.minecraft.data.BuiltinRegistries", "NOISE_GENERATOR_SETTINGS").get(null);
        settings = method("net.minecraft.core.Registry", "getOrThrow(net.minecraft.resources.ResourceKey)").invoke(all, key);
        fill = method(G + "NoiseBasedChunkGenerator", "fillFromNoise(" + L + "LevelAccessor," + L + "StructureFeatureManager," + C + "ChunkAccess)");
        surface = method(G + "NoiseBasedChunkGenerator", "buildSurfaceAndBedrock(net.minecraft.server.level.WorldGenRegion," + C + "ChunkAccess)");
        carve = method(C + "ChunkGenerator", "applyCarvers(long," + B + "BiomeManager," + C + "ChunkAccess," + G + "GenerationStep$Carving)");
        makeBiomes = method(C + "ChunkGenerator", "createBiomes(net.minecraft.core.Registry," + C + "ChunkAccess)");
        blockAt = method(C + "ProtoChunk", "getBlockState(net.minecraft.core.BlockPos)");
        obfuscate = method(B + "BiomeManager", "obfuscateSeed(long)");
        noiseBiome = method(B + "OverworldBiomeSource", "getNoiseBiome(int,int,int)");
        biomeKey = method("net.minecraft.core.Registry", "getId(java.lang.Object)");
        // Groups of blocks, such as all stones that ore can replace, come from data files in the jar.
        Object pack = make("net.minecraft.server.packs.VanillaPackResources", new Class<?>[] { String[].class }, (Object) new String[] { "minecraft" });
        String res = "net.minecraft.server.ServerResources", select = "net.minecraft.commands.Commands$CommandSelection";
        java.util.concurrent.Executor here = Runnable::run;
        Object future = method(res, "loadResources(java.util.List," + select + ",int,java.util.concurrent.Executor,java.util.concurrent.Executor)").invoke(null, Collections.singletonList(pack), field(select, "DEDICATED").get(null), 2, here, here);
        loaded = ((java.util.concurrent.CompletableFuture<?>) future).get();
        method(res, "updateGlobals()").invoke(loaded);
        Field u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        u.setAccessible(true);
        unsafe = (sun.misc.Unsafe) u.get(null);
    }

    static Object make(String name, Class<?>[] types, Object... values) throws Exception {
        Constructor<?> c = type(name).getDeclaredConstructor(types);
        c.setAccessible(true);
        return c.newInstance(values);
    }

    /** One world. */
    final long seed;
    final Object source, generator, biomeManager, region;

    Terrain(long seed) throws Exception {
        this.seed = seed;
        source = make(B + "OverworldBiomeSource", new Class<?>[] { long.class, boolean.class, boolean.class, type("net.minecraft.core.Registry") }, seed, false, false, biomes);
        java.util.function.Supplier<Object> s = () -> settings;
        generator = make(G + "NoiseBasedChunkGenerator", new Class<?>[] { type(B + "BiomeSource"), long.class, java.util.function.Supplier.class }, source, seed, s);
        Object zoomer = field(B + "FuzzyOffsetConstantColumnBiomeZoomer", "INSTANCE").get(null);
        biomeManager = make(B + "BiomeManager", new Class<?>[] { type(B + "BiomeManager$NoiseBiomeSource"), long.class, type(B + "BiomeZoomer") }, source, obfuscate.invoke(null, seed), zoomer);
        // The surface step only asks the region for the seed and for biomes.
        region = unsafe.allocateInstance(type("net.minecraft.server.level.WorldGenRegion"));
        set(region, "net.minecraft.server.level.WorldGenRegion", "biomeManager", biomeManager);
        Field f = field("net.minecraft.server.level.WorldGenRegion", "seed");
        unsafe.putLong(region, unsafe.objectFieldOffset(f), seed);
    }

    static void set(Object o, String owner, String name, Object value) throws Exception {
        unsafe.putObject(o, unsafe.objectFieldOffset(field(owner, name)), value);
    }

    /** Tells the game which structures are near. None if this is not set. */
    Object starts;

    /** The blocks of a chunk after each stage, 256 layers from the bottom, each row by row from north to south. */
    String[][] chunk(int cx, int cz) throws Exception { return chunk(cx, cz, null); }

    /** With `times` the blocks are not read, and the nanoseconds of each stage are added there. */
    String[][] chunk(int cx, int cz, long[] times) throws Exception { return chunk(cx, cz, times, new Object[1]); }

    String[][] chunk(int cx, int cz, long[] times, Object[] made) throws Exception {
        long t0 = System.nanoTime();
        Object pos = make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, cx, cz);
        Object none = field(C + "UpgradeData", "EMPTY").get(null);
        Object chunk = make(C + "ProtoChunk", new Class<?>[] { type(L + "ChunkPos"), type(C + "UpgradeData") }, pos, none);
        made[0] = chunk;
        makeBiomes.invoke(generator, biomes, chunk);
        long t1 = System.nanoTime();
        Object level = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(L + "LevelAccessor") }, (p, m, a) -> {
            if (type(C + "ChunkAccess").isAssignableFrom(m.getReturnType())) return chunk;
            throw new UnsupportedOperationException(m.toString());
        });
        Object structures = starts != null ? starts : make(L + "StructureFeatureManager", new Class<?>[] { type(L + "LevelAccessor"), type(G + "WorldGenSettings") }, level, null);
        String[][] out = new String[STAGES.length][];
        long t2 = System.nanoTime();
        fill.invoke(generator, level, structures, chunk);
        long t3 = System.nanoTime();
        if (times == null) out[0] = read(chunk, cx, cz);
        long t4 = System.nanoTime();
        surface.invoke(generator, region, chunk);
        long t5 = System.nanoTime();
        if (times == null) out[1] = read(chunk, cx, cz);
        long t6 = System.nanoTime();
        carve.invoke(generator, seed, biomeManager, chunk, field(G + "GenerationStep$Carving", "AIR").get(null));
        long t7 = System.nanoTime();
        if (times == null) out[2] = read(chunk, cx, cz);
        long t8 = System.nanoTime();
        carve.invoke(generator, seed, biomeManager, chunk, field(G + "GenerationStep$Carving", "LIQUID").get(null));
        if (times == null) out[3] = read(chunk, cx, cz); else {
            long[] d = { t1 - t0 + t3 - t2, t5 - t4, t7 - t6, System.nanoTime() - t8 };
            for (int k = 0; k < 4; k++) times[k] += d[k];
        }
        return out;
    }

    static String[] read(Object chunk, int cx, int cz) throws Exception {
        Object at = make("net.minecraft.core.BlockPos$MutableBlockPos", new Class<?>[0]);
        Method move = method("net.minecraft.core.BlockPos$MutableBlockPos", "set(int,int,int)");
        String[] out = new String[65536];
        for (int y = 0; y < 256; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            out[y << 8 | z << 4 | x] = name(blockAt.invoke(chunk, move.invoke(at, cx * 16 + x, y, cz * 16 + z)));
        return out;
    }

    static final Map<Object, String> known = new IdentityHashMap<>();

    static String name(Object state) {
        // Block{minecraft:grass_block}[snowy=false]
        return known.computeIfAbsent(state, s -> s.toString().replaceAll("^Block\\{minecraft:([a-z_]+)\\}.*$", "$1"));
    }

    /** FNV-1a over the names, which do not depend on any numbering. */
    static long hash(String[] blocks) {
        long h = 0xcbf29ce484222325L;
        for (String b : blocks) {
            for (int i = 0; i < b.length(); i++) h = (h ^ b.charAt(i)) * 0x100000001b3L;
            h = (h ^ '\n') * 0x100000001b3L;
        }
        return h;
    }

    /** Starts the game's classes. They take over the standard output, so the old one comes back. */
    static PrintStream open(String jar, String map) throws Exception {
        PrintStream out = System.out;
        loader = new URLClassLoader(new URL[] { new File(jar).toURI().toURL() }, ClassLoader.getPlatformClassLoader());
        Thread.currentThread().setContextClassLoader(loader);
        names(map);
        start();
        System.setOut(out);
        return out;
    }

    /** A random place, more often in a biome that was rare so far. */
    int[] place(Random random, Map<String, Integer> seen, int done) throws Exception {
        int far = done % 4 == 0 ? 20 : done % 4 == 1 ? 1000 : 1870000, cx = 0, cz = 0;
        String biome = "";
        for (int tries = 0; tries < 400; tries++) {
            cx = random.nextInt(2 * far) - far;
            cz = random.nextInt(2 * far) - far;
            biome = "" + biomeKey.invoke(biomes, noiseBiome.invoke(source, cx * 4 + 2, 0, cz * 4 + 2));
            if (seen.getOrDefault(biome, 0) * 40 <= done + tries * tries / 40) break;
        }
        seen.merge(biome, 1, Integer::sum);
        return new int[] { cx, cz };
    }

    /** A chunk after all four stages. */
    Object carved(int cx, int cz) throws Exception {
        Object[] out = new Object[1];
        chunk(cx, cz, new long[4], out);
        return out[0];
    }

    static String key(String registry, Object value) throws Exception {
        Object r = field("net.minecraft.core.Registry", registry).get(null);
        return method("net.minecraft.core.Registry", "getKey(java.lang.Object)").invoke(r, value).toString().replace("minecraft:", "");
    }

    /** id name depth scale temperature modifier builder top under underwater, then the carvers with their chances. */
    static void printBiomes(PrintStream out) throws Exception {
        String biome = B + "Biome", plan = B + "BiomeGenerationSettings", built = G + "surfacebuilders.";
        Method keys = method("net.minecraft.core.Registry", "getKey(java.lang.Object)");
        TreeMap<Integer, String> lines = new TreeMap<>();
        for (Object b : (Iterable<?>) biomes) {
            Object p = field(biome, "generationSettings").get(b), climate = field(biome, "climateSettings").get(b);
            Object s = ((java.util.function.Supplier<?>) field(plan, "surfaceBuilder").get(p)).get(), c = field(built + "ConfiguredSurfaceBuilder", "config").get(s);
            StringBuilder l = new StringBuilder(keys.invoke(biomes, b).toString().replace("minecraft:", ""));
            l.append(" " + field(biome, "depth").get(b) + " " + field(biome, "scale").get(b));
            l.append(" " + field(B + "Biome$ClimateSettings", "temperature").get(climate) + " " + field(B + "Biome$ClimateSettings", "temperatureModifier").get(climate));
            l.append(" " + key("SURFACE_BUILDER", field(built + "ConfiguredSurfaceBuilder", "surfaceBuilder").get(s)));
            for (String m : new String[] { "topMaterial", "underMaterial", "underwaterMaterial" }) l.append(" " + name(field(built + "SurfaceBuilderBaseConfiguration", m).get(c)));
            for (String step : new String[] { "AIR", "LIQUID" }) {
                l.append(" " + step.toLowerCase());
                Object at = field(G + "GenerationStep$Carving", step).get(null);
                for (Object w : (List<?>) method(plan, "getCarvers(" + G + "GenerationStep$Carving)").invoke(p, at)) {
                    Object v = ((java.util.function.Supplier<?>) w).get();
                    l.append(" " + key("CARVER", field(G + "carver.ConfiguredWorldCarver", "worldCarver").get(v)) + "=" + field(G + "feature.configurations.ProbabilityFeatureConfiguration", "probability").get(field(G + "carver.ConfiguredWorldCarver", "config").get(v)));
                }
            }
            lines.put((Integer) biomeKey.invoke(biomes, b), l.toString());
        }
        for (Map.Entry<Integer, String> e : lines.entrySet()) out.println(e.getKey() + " " + e.getValue());
    }

    /** One line for each feature: biome, step, place in the list, JSON by the game's own codec. */
    static void printFeatures(PrintStream out) throws Exception {
        String plan = B + "BiomeGenerationSettings", made = G + "feature.ConfiguredFeature";
        Object codec = field(made, "DIRECT_CODEC").get(null);
        Class<?> ops = Class.forName("com.mojang.serialization.DynamicOps", true, loader), encoder = Class.forName("com.mojang.serialization.Encoder", true, loader);
        Object json = Class.forName("com.mojang.serialization.JsonOps", true, loader).getField("INSTANCE").get(null);
        Method encode = encoder.getMethod("encodeStart", ops, Object.class), keys = method("net.minecraft.core.Registry", "getKey(java.lang.Object)");
        for (Object b : (Iterable<?>) biomes) {
            List<?> steps = (List<?>) field(plan, "features").get(field(B + "Biome", "generationSettings").get(b));
            for (int s = 0; s < steps.size(); s++) {
                List<?> list = (List<?>) steps.get(s);
                for (int k = 0; k < list.size(); k++) {
                    Object f = ((java.util.function.Supplier<?>) list.get(k)).get(), r = encode.invoke(codec, json, f);
                    Object value = ((Optional<?>) r.getClass().getMethod("result").invoke(r)).map(v -> (Object) v).orElse(r);
                    out.println(keys.invoke(biomes, b).toString().replace("minecraft:", "") + " " + s + " " + k + " " + value);
                }
            }
        }
    }

    public static void main(String[] a) throws Exception {
        PrintStream out = open(a[1], a[2]);
        if (a[0].equals("features")) { printFeatures(out); return; }
        if (a[0].equals("biomes")) { printBiomes(out); return; }
        if (a[0].equals("bench")) {
            int n = a.length > 3 ? Integer.parseInt(a[3]) : 1024, rounds = 12;
            long[] best = { Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE };
            for (int r = 0; r < rounds; r++) {
                Terrain t = new Terrain(r % 5 * 977);
                long[] times = new long[4];
                for (long k = 0; k < n; k++) t.chunk((int) (k * 7919 % 100003) - 50000, (int) (k * 104729 % 100019) - 50000, times);
                // The first rounds only warm up the compiler.
                if (r >= rounds / 2) for (int k = 0; k < 4; k++) best[k] = Math.min(best[k], times[k] / n);
            }
            long sum = 0;
            for (int k = 0; k < 4; k++) out.println(STAGES[k] + ": " + (sum += best[k]) + " ns for a chunk up to here, " + best[k] + " of them for this stage");
            return;
        }
        if (a[0].equals("dump")) {
            String[] b = new Terrain(Long.parseLong(a[3])).chunk(Integer.parseInt(a[4]), Integer.parseInt(a[5]))[Arrays.asList(STAGES).indexOf(a[6])];
            StringBuilder s = new StringBuilder();
            for (String x : b) s.append(x).append('\n');
            out.print(s);
            return;
        }
        // Half of the cases lie where a listed biome is, so that every surface occurs.
        int worlds = Integer.parseInt(a[4]), each = Integer.parseInt(a[5]);
        Random random = new Random(Long.parseLong(a[6]));
        long[] special = { 0, 1, -1, Long.MIN_VALUE, Long.MAX_VALUE, 1L << 32, 1L << 48, 42 };
        try (PrintWriter file = new PrintWriter(new BufferedWriter(new FileWriter(a[3])))) {
            Map<String, Integer> seen = new TreeMap<>();
            for (int w = 0; w < worlds; w++) {
                long seed = w < special.length && a[6].equals("1") ? special[w] : random.nextLong();
                Terrain t = new Terrain(seed);
                for (int k = 0; k < each; k++) {
                    int[] at = t.place(random, seen, w * each + k);
                    int cx = at[0], cz = at[1];
                    String[][] b = t.chunk(cx, cz);
                    for (int s = 0; s < STAGES.length; s++) file.printf("%d %d %d %s %016x%n", seed, cx, cz, STAGES[s], hash(b[s]));
                }
            }
            out.println(seen);
            Set<String> blocks = new TreeSet<>(known.values());
            out.println(blocks);
        }
    }
}
