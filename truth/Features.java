import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Lets Mojang's own 1.16.5 classes place trees, ores and everything else that stands on the finished ground. Each feature is
 * placed alone on fresh ground, since each has its own random numbers.
 *
 *   Features golden JAR MAP OUT WORLDS PLACES SEED   a line for each feature: SEED CX CZ STEP PLACE CHANGED HASH
 *   Features diff   JAR MAP SEED CX CZ STEP PLACE    every block that one feature changed
 *   Features blocks JAR MAP          the game's numbers of all block states, their names and what the game knows about them
 *   Features turns JAR MAP           for every block state its number when it is turned by 90, 180 and 270 degrees clockwise, and mirrored left to right and front to back
 *   Features bench  JAR MAP [CHUNKS]   nanoseconds for everything that is placed in a chunk, and for the ores alone, one thread, best round after the warm up
 *   Features states JAR MAP WORLDS PLACES SEED       every block state that occurs when all features are placed
 *
 * PLACE is the number in the biome's list, or `all` for all features of all steps in the order of the game. Blocks are
 * compared in the 3 x 3 chunks around, with all their properties. The hash goes over lines `X Y Z BLOCK`, where X and Z count
 * from the corner of the chunk in the middle, sorted by Y, Z, X.
 */
public class Features extends Terrain {
    static final String RN = G + "WorldgenRandom";
    static Method setDecorationSeed, setFeatureSeed, place;
    static Object lightEngine;

    Features(long seed) throws Exception { super(seed); }

    static void prepare() throws Exception {
        setDecorationSeed = method(RN, "setDecorationSeed(long,int,int)");
        setFeatureSeed = method(RN, "setFeatureSeed(long,int,int)");
        place = method(G + "feature.ConfiguredFeature", "place(" + L + "WorldGenLevel," + C + "ChunkGenerator,java.util.Random,net.minecraft.core.BlockPos)");
        // No light is known yet when the game places features. Then the sky counts as full light.
        Object getter = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(C + "LightChunkGetter") }, (p, m, a) -> null);
        lightEngine = make(L + "lighting.LevelLightEngine", new Class<?>[] { type(C + "LightChunkGetter"), boolean.class, boolean.class }, getter, true, true);
    }

    /** The kinds of structures that the game places in a step, before the features. */
    static List<?> structures(Object biome, int step) throws Exception {
        Object list = ((Map<?, ?>) field(B + "Biome", "structuresByStep").get(biome)).get(step);
        return list == null ? Collections.emptyList() : (List<?>) list;
    }

    /** Gives the ground of a chunk. */
    interface Maker { Object make(int cx, int cz) throws Exception; }

    /** Finished ground around a chunk, and what the game needs to change it. */
    class Ground {
        final int cx, cz, reach;
        final Object[] chunks;
        final Object region;

        Ground(int cx, int cz) throws Exception { this(cx, cz, 1); }

        /** With the ground of `reach` chunks in each direction. */
        Ground(int cx, int cz, int reach) throws Exception { this(cx, cz, reach, Features.this::carved); }

        Ground(int cx, int cz, int reach, Maker maker) throws Exception {
            this.cx = cx;
            this.cz = cz;
            this.reach = reach;
            int side = 2 * reach + 1;
            chunks = new Object[side * side];
            String wr = "net.minecraft.server.level.WorldGenRegion";
            Object status = field(C + "ChunkStatus", "LIQUID_CARVERS").get(null);
            for (int k = 0; k < side * side; k++) {
                chunks[k] = maker.make(cx - reach + k % side, cz - reach + k / side);
                method(C + "ProtoChunk", "setStatus(" + C + "ChunkStatus)").invoke(chunks[k], status);
            }
            region = unsafe.allocateInstance(type(wr));
            set(region, wr, "cache", Arrays.asList(chunks));
            for (Object[] v : new Object[][] { { "x", cx }, { "z", cz }, { "size", side } }) unsafe.putInt(region, unsafe.objectFieldOffset(field(wr, (String) v[0])), (Integer) v[1]);
            unsafe.putLong(region, unsafe.objectFieldOffset(field(wr, "seed")), seed);
            set(region, wr, "random", new Random(0));
            set(region, wr, "biomeManager", biomeManager);
            set(region, wr, "dimensionType", field(L + "dimension.DimensionType", "DEFAULT_OVERWORLD").get(null));
            set(region, wr, "firstPos", make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, cx - reach, cz - reach));
            set(region, wr, "lastPos", make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, cx + reach, cz + reach));
            Object ticks = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(L + "TickList") }, (p, m, a) -> m.getReturnType() == boolean.class ? (Object) false : null);
            set(region, wr, "blockTicks", ticks);
            set(region, wr, "liquidTicks", ticks);
            set(region, wr, "structureFeatureManager", starts != null ? starts : make(L + "StructureFeatureManager", new Class<?>[] { type(L + "LevelAccessor"), type(G + "WorldGenSettings") }, region, null));
            // Only asked for the light and the height of the sea.
            Object level = unsafe.allocateInstance(type("net.minecraft.server.level.ServerLevel"));
            Object source = unsafe.allocateInstance(type("net.minecraft.server.level.ServerChunkCache"));
            set(level, "net.minecraft.server.level.ServerLevel", "chunkSource", source);
            set(source, "net.minecraft.server.level.ServerChunkCache", "lightEngine", lightEngine);
            set(level, "net.minecraft.server.level.ServerLevel", "server", server());
            // Bees ask for these two when they move into their nest.
            set(level, L + "Level", "random", new Random(0));
            set(level, L + "Level", "profiler", (java.util.function.Supplier<Object>) () -> { try { return field("net.minecraft.util.profiling.InactiveProfiler", "INSTANCE").get(null); } catch (Exception e) { throw new IllegalStateException(e); } });
            // Mobs that come with a structure ask how hard the game is. They are not compared.
            Object normal = field("net.minecraft.world.Difficulty", "NORMAL").get(null);
            Object data = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(L + "storage.WritableLevelData") }, (p, m, a) ->
                m.getReturnType() == long.class ? (Object) 0L : m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == float.class ? (Object) 0f : m.getReturnType() == boolean.class ? (Object) false : m.getReturnType().isInstance(normal) ? normal : null);
            set(level, L + "Level", "levelData", data);
            set(region, wr, "levelData", data);
            set(level, "net.minecraft.server.level.ServerLevel", "structureFeatureManager", starts);
            set(level, L + "Level", "dimensionType", field(L + "dimension.DimensionType", "DEFAULT_OVERWORLD").get(null));
            set(region, wr, "level", level);
        }

        /** One of the 3 x 3 chunks in the middle. */
        Object near(int k) { return chunks[(k / 3 + reach - 1) * (2 * reach + 1) + k % 3 + reach - 1]; }

        String[][] read() throws Exception {
            String[][] out = new String[9][];
            for (int k = 0; k < 9; k++) out[k] = states(near(k));
            return out;
        }

        /** Places one feature of the biome in the middle of the chunk, or all when `only` is null. */
        void place(int[] only) throws Exception {
            Object biome = noiseBiome.invoke(source, (cx << 2) + 2, 2, (cz << 2) + 2);
            Object random = make(RN, new Class<?>[0]);
            long own = (Long) setDecorationSeed.invoke(random, seed, cx * 16, cz * 16);
            Object pos = make("net.minecraft.core.BlockPos", new Class<?>[] { int.class, int.class, int.class }, cx * 16, 0, cz * 16);
            List<?> steps = (List<?>) field(B + "BiomeGenerationSettings", "features").get(field(B + "Biome", "generationSettings").get(biome));
            for (int s = 0; s < steps.size(); s++) {
                List<?> list = (List<?>) steps.get(s);
                // The game counts on after the structures of the same step.
                int structures = structures(biome, s).size();
                for (int k = 0; k < list.size(); k++) {
                    if (only != null && (only[0] != s || only[1] != k)) continue;
                    setFeatureSeed.invoke(random, own, structures + k, s);
                    place.invoke(fresh(((java.util.function.Supplier<?>) list.get(k)).get()), region, generator, random, pos);
                }
            }
        }

        /** Puts the blocks back that `text` lists. Every later feature starts on the same ground. */
        void undo(String text, String[][] before) throws Exception {
            Method set = method(C + "ProtoChunk", "setBlockState(net.minecraft.core.BlockPos," + L + "block.state.BlockState,boolean)");
            for (String line : text.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split(" ");
                int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), z = Integer.parseInt(p[2]), k = (z + 16) / 16 * 3 + (x + 16) / 16;
                Object pos = make("net.minecraft.core.BlockPos", new Class<?>[] { int.class, int.class, int.class }, cx * 16 + x, y, cz * 16 + z);
                set.invoke(near(k), pos, byName.get(before[k][y << 8 | (z & 15) << 4 | x & 15]), false);
            }
        }

        List<int[]> list() throws Exception {
            Object biome = noiseBiome.invoke(source, (cx << 2) + 2, 2, (cz << 2) + 2);
            List<?> steps = (List<?>) field(B + "BiomeGenerationSettings", "features").get(field(B + "Biome", "generationSettings").get(biome));
            List<int[]> out = new ArrayList<>();
            for (int s = 0; s < steps.size(); s++) for (int k = 0; k < ((List<?>) steps.get(s)).size(); k++) out.add(new int[] { s, k });
            return out;
        }
    }

    /** What `blocks` tells of a state, lowest bit first. The six sides are down, up, north, south, west, east. */
    static long flags(Object state, Object nowhere, Object origin) throws Exception {
        String base = L + "block.state.BlockBehaviour$BlockStateBase", material = L + "material.Material", fluid = L + "material.FluidState", at = "(" + L + "BlockGetter,net.minecraft.core.BlockPos";
        Object m = field(base, "material").get(state), f = method(base, "getFluidState()").invoke(state);
        List<Object> bits = new ArrayList<>();
        bits.add(field(base, "isAir").get(state));
        for (String n : new String[] { "blocksMotion", "solid", "replaceable", "liquid" }) bits.add(field(material, n).get(m));
        for (String n : new String[] { "WATER", "LAVA" }) bits.add(method(fluid, "is(net.minecraft.tags.Tag)").invoke(f, field("net.minecraft.tags.FluidTags", n).get(null)));
        bits.add(method(fluid, "isSource()").invoke(f));
        Method sturdy = method(base, "isFaceSturdy" + at + ",net.minecraft.core.Direction)");
        for (Object side : type("net.minecraft.core.Direction").getEnumConstants()) bits.add(sturdy.invoke(state, nowhere, origin, side));
        bits.add(field(base, "canOcclude").get(state));
        bits.add(method(base, "isSolidRender" + at + ")").invoke(state, nowhere, origin));
        bits.add(method(base, "isCollisionShapeFullBlock" + at + ")").invoke(state, nowhere, origin));
        for (String n : new String[] { "LEAVES", "LOGS" }) bits.add(method(base, "is(net.minecraft.tags.Tag)").invoke(state, field("net.minecraft.tags.BlockTags", n).get(null)));
        long out = 0;
        for (int i = 0; i < bits.size(); i++) if ((Boolean) bits.get(i)) out |= 1L << i;
        return out;
    }

    static void printBlocks(PrintStream out) throws Exception {
        Object nowhere = field(L + "EmptyBlockGetter", "INSTANCE").get(null), origin = make("net.minecraft.core.BlockPos", new Class<?>[] { int.class, int.class, int.class }, 0, 0, 0);
        Object registry = field(L + "block.Block", "BLOCK_STATE_REGISTRY").get(null);
        Method byId = method("net.minecraft.core.IdMapper", "byId(int)");
        for (int id = 0; ; id++) {
            Object s = byId.invoke(registry, id);
            if (s == null) break;
            out.println(id + " " + s.toString().replaceAll("^Block\\{minecraft:([a-z_0-9]+)\\}", "$1") + " " + flags(s, nowhere, origin));
        }
    }

    static void printTurns(PrintStream out) throws Exception {
        Object registry = field(L + "block.Block", "BLOCK_STATE_REGISTRY").get(null);
        Method byId = method("net.minecraft.core.IdMapper", "byId(int)"), id = method("net.minecraft.core.IdMapper", "getId(java.lang.Object)");
        String base = L + "block.state.BlockBehaviour$BlockStateBase", r = L + "block.Rotation", m = L + "block.Mirror";
        for (int k = 0; ; k++) {
            Object s = byId.invoke(registry, k);
            if (s == null) break;
            StringBuilder line = new StringBuilder("" + k);
            for (String n : new String[] { "CLOCKWISE_90", "CLOCKWISE_180", "COUNTERCLOCKWISE_90" }) line.append(' ').append(id.invoke(registry, method(base, "rotate(" + r + ")").invoke(s, field(r, n).get(null))));
            for (String n : new String[] { "LEFT_RIGHT", "FRONT_BACK" }) line.append(' ').append(id.invoke(registry, method(base, "mirror(" + m + ")").invoke(s, field(m, n).get(null))));
            out.println(line);
        }
    }

    static Object theServer;

    /** A server that never starts. It knows the templates of structures, and it forgets what it is told to do. */
    static Object server() throws Exception {
        if (theServer != null) return theServer;
        Object s = unsafe.allocateInstance(type("net.minecraft.server.dedicated.DedicatedServer"));
        set(s, "net.minecraft.util.thread.BlockableEventLoop", "pendingRunnables", new java.util.concurrent.ConcurrentLinkedQueue<>());
        String storage = L + "storage.LevelStorageSource";
        Object access = method(storage, "createAccess(java.lang.String)").invoke(method(storage, "createDefault(java.nio.file.Path)").invoke(null, java.nio.file.Files.createTempDirectory("truth")), "truth");
        Object fixer = method("net.minecraft.util.datafix.DataFixers", "getDataFixer()").invoke(null), resources = method("net.minecraft.server.ServerResources", "getResourceManager()").invoke(loaded);
        Object templates = make(G + "structure.templatesystem.StructureManager", new Class<?>[] { type("net.minecraft.server.packs.resources.ResourceManager"), type(storage + "$LevelStorageAccess"), Class.forName("com.mojang.datafixers.DataFixer", true, loader) }, resources, access, fixer);
        set(s, "net.minecraft.server.MinecraftServer", "structureManager", templates);
        // Villagers look up their biome there.
        set(s, "net.minecraft.server.MinecraftServer", "registryHolder", method("net.minecraft.core.RegistryAccess", "builtin()").invoke(null));
        return theServer = s;
    }

    static final Map<Object, Object> texts = new IdentityHashMap<>();

    /**
     * A new copy of a feature. The game sorts its lists of weighted blocks again at every draw and never puts them back, so
     * whether it places grass or fern depends on all chunks it made before. Here every feature starts with the list as written.
     */
    static Object fresh(Object feature) throws Exception {
        Object codec = field(G + "feature.ConfiguredFeature", "DIRECT_CODEC").get(null);
        Class<?> ops = Class.forName("com.mojang.serialization.DynamicOps", true, loader);
        Object json = Class.forName("com.mojang.serialization.JsonOps", true, loader).getField("INSTANCE").get(null);
        if (!texts.containsKey(feature)) {
            Object r = Class.forName("com.mojang.serialization.Encoder", true, loader).getMethod("encodeStart", ops, Object.class).invoke(codec, json, feature);
            texts.put(feature, ((Optional<?>) r.getClass().getMethod("result").invoke(r)).get());
        }
        Object r = Class.forName("com.mojang.serialization.Decoder", true, loader).getMethod("parse", ops, Object.class).invoke(codec, json, texts.get(feature));
        return ((Optional<?>) r.getClass().getMethod("result").invoke(r)).get();
    }

    static final Map<Object, String> full = new IdentityHashMap<>();
    static final Map<String, Object> byName = new HashMap<>();

    /** All blocks of a chunk with their properties. */
    static String[] states(Object chunk) throws Exception {
        Object[] sections = (Object[]) field(C + "ProtoChunk", "sections").get(chunk);
        Method get = method(C + "LevelChunkSection", "getBlockState(int,int,int)");
        String[] out = new String[65536];
        Arrays.fill(out, "air");
        for (int s = 0; s < 16; s++) {
            if (sections[s] == null) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                out[(s * 16 + y) << 8 | z << 4 | x] = full.computeIfAbsent(get.invoke(sections[s], x, y, z), v -> {
                    String n = v.toString().replaceAll("^Block\\{minecraft:([a-z_0-9]+)\\}", "$1");
                    byName.put(n, v);
                    return n;
                });
        }
        return out;
    }

    static String changes(String[][] before, String[][] after, int[] count) {
        StringBuilder out = new StringBuilder();
        for (int y = 0; y < 256; y++) for (int z = -16; z < 32; z++) for (int x = -16; x < 32; x++) {
            int k = (z + 16) / 16 * 3 + (x + 16) / 16, at = y << 8 | (z & 15) << 4 | x & 15;
            if (before[k][at].equals(after[k][at])) continue;
            out.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(after[k][at]).append('\n');
            count[0]++;
        }
        return out.toString();
    }

    public static void main(String[] a) throws Exception {
        PrintStream out = open(a[1], a[2]);
        prepare();
        if (a[0].equals("diff")) {
            Features w = new Features(Long.parseLong(a[3]));
            int cx = Integer.parseInt(a[4]), cz = Integer.parseInt(a[5]);
            String[][] before = w.new Ground(cx, cz).read();
            Ground g = w.new Ground(cx, cz);
            g.place(a.length < 8 || a[7].equals("all") ? null : new int[] { Integer.parseInt(a[6]), Integer.parseInt(a[7]) });
            out.print(changes(before, g.read(), new int[1]));
            return;
        }
        if (a[0].equals("bench")) {
            int n = a.length > 3 ? Integer.parseInt(a[3]) : 60;
            long[] best = { Long.MAX_VALUE, Long.MAX_VALUE };
            for (int r = 0; r < 8; r++) {
                Features w = new Features(r % 4 * 977);
                long[] sum = new long[2];
                for (long k = 0; k < n; k++) {
                    Ground g = w.new Ground((int) (k * 7919 % 100003) - 50000, (int) (k * 104729 % 100019) - 50000);
                    long t = System.nanoTime();
                    // Step 6 has the ores. What was placed before stays, like in a real world.
                    for (int[] f : g.list()) if (f[0] == 6) g.place(f);
                    long u = System.nanoTime();
                    for (int[] f : g.list()) if (f[0] != 6) g.place(f);
                    sum[0] += u - t;
                    sum[1] += System.nanoTime() - t;
                }
                // The first rounds only warm up the compiler.
                if (r >= 4) for (int k = 0; k < 2; k++) best[k] = Math.min(best[k], sum[k] / n);
            }
            out.println("ores: " + best[0] + " ns for a chunk, everything that is placed: " + best[1] + " ns");
            return;
        }
        if (a[0].equals("turns")) { printTurns(out); return; }
        if (a[0].equals("blocks")) { printBlocks(out); return; }
        if (a[0].equals("states")) {
            Random random = new Random(Long.parseLong(a[5]));
            Map<String, Integer> seen = new TreeMap<>();
            for (int n = 0, each = Integer.parseInt(a[4]); n < Integer.parseInt(a[3]) * each; n += each) {
                Features w = new Features(random.nextLong());
                for (int k = 0; k < each; k++) {
                    int[] at = w.place(random, seen, n + k);
                    Ground g = w.new Ground(at[0], at[1]);
                    g.place(null);
                    g.read();
                }
            }
            new TreeSet<>(full.values()).forEach(out::println);
            return;
        }
        Random random = new Random(Long.parseLong(a[6]));
        Map<String, Integer> seen = new TreeMap<>();
        try (PrintWriter file = new PrintWriter(new BufferedWriter(new FileWriter(a[3])))) {
            for (int n = 0, worlds = Integer.parseInt(a[4]), each = Integer.parseInt(a[5]); n < worlds; n++) {
                long seed = random.nextLong();
                Features w = new Features(seed);
                for (int k = 0; k < each; k++) {
                    int[] at = w.place(random, seen, n * each + k);
                    Ground g = w.new Ground(at[0], at[1]);
                    String[][] before = g.read();
                    List<int[]> list = g.list();
                    list.add(null);
                    for (int[] f : list) {
                        g.place(f);
                        int[] count = { 0 };
                        String text = changes(before, g.read(), count);
                        file.printf("%d %d %d %s %d %016x%n", seed, at[0], at[1], f == null ? "all all" : f[0] + " " + f[1], count[0], hash(new String[] { text }));
                        g.undo(text, before);
                    }
                    if (!Arrays.deepEquals(before, g.read())) throw new IllegalStateException("the ground did not come back");
                }
            }
        }
        out.println(seen);
    }
}
