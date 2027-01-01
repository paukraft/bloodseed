import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Lets Mojang's own 1.16.5 classes make a whole piece of a world with everything in it: ground, caves, structures, ores, trees.
 *
 *   Area golden JAR MAP OUT SEED X Z W H [WITHOUT]   chunks X to X + W - 1 and Z to Z + H - 1
 *   Area bench  JAR MAP [SIDE]                       nanoseconds for each finished chunk of SIDE x SIDE chunks with everything in them, one
 *                                                    thread, best round after the warm up. Only the game's own methods count, and not the
 *                                                    time in which it finds and lays out structures.
 *
 * In the game it depends on the player which chunk comes first, and where trees of two chunks meet this can be seen. Here the order
 * is fixed: strips of 6 chunks from west to east, in a strip row by row from north to south, in a row from west to east. The first
 * strip and the first row start one chunk outside, and one chunk outside is also the end, so that everything that reaches into the
 * area is there. WITHOUT can be `structures` or `features`.
 *
 * OUT gets the game's number of every block state, 2 bytes each, lowest first: chunk by chunk, row by row, in each chunk 256 layers
 * from the bottom, each row by row from north to south.
 */
public class Area extends Structures {
    static final int STRIP = 6, FAR = 8;
    /** What the game knows of each chunk before it makes any ground: which structures start there, and which reach into it. */
    final Map<Long, Object> plans = new HashMap<>();
    final Map<Long, Object> grounds = new HashMap<>();
    /** The same ground again, only to ask for its height. */
    final Map<Long, Object> spare = new HashMap<>();

    Area(long seed) throws Exception { super(seed); }

    static long key(int x, int z) { return (long) x << 32 | z & 0xffffffffL; }

    /** Finds all structures whose start is at most FAR chunks from the area, and tells every chunk which of them reach into it. */
    void plan(int x0, int z0, int x1, int z1) throws Exception {
        for (int z = z0 - FAR; z <= z1 + FAR; z++) for (int x = x0 - FAR; x <= x1 + FAR; x++) {
            Object chunk = make(C + "ProtoChunk", new Class<?>[] { type(L + "ChunkPos"), type(C + "UpgradeData") }, make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, x, z), field(C + "UpgradeData", "EMPTY").get(null));
            plans.put(key(x, z), chunk);
            for (Object start : starts(x, z).values()) method(C + "ProtoChunk", "setStartForFeature(" + SF + "," + SS + ")").invoke(chunk, method(SS, "getFeature()").invoke(start), start);
        }
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) for (int i = x - FAR; i <= x + FAR; i++) for (int j = z - FAR; j <= z + FAR; j++)
            for (Map.Entry<?, ?> e : ((Map<?, ?>) method(C + "ProtoChunk", "getAllStarts()").invoke(plans.get(key(i, j)))).entrySet())
                if (touches(e.getValue(), x, z)) method(C + "ProtoChunk", "addReferenceForFeature(" + SF + ",long)").invoke(plans.get(key(x, z)), e.getKey(), method(L + "ChunkPos", "asLong(int,int)").invoke(null, i, j));
        Object level = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(L + "LevelAccessor") }, (p, m, a) -> {
            if (!type(C + "ChunkAccess").isAssignableFrom(m.getReturnType())) throw new UnsupportedOperationException(m.toString());
            return plans.get(key((Integer) a[0], (Integer) a[1]));
        });
        Object settings = unsafe.allocateInstance(type(G + "WorldGenSettings"));
        unsafe.putBoolean(settings, unsafe.objectFieldOffset(field(G + "WorldGenSettings", "generateFeatures")), true);
        starts = make(L + "StructureFeatureManager", new Class<?>[] { type(L + "LevelAccessor"), type(G + "WorldGenSettings") }, level, settings);
    }

    /** All that stands in a chunk: in each step the structures, then the features. */
    void fill(int cx, int cz, boolean structures, boolean features) throws Exception {
        Ground g = new Ground(cx, cz, 2, (x, z) -> {
            // A ruined portal can throw a few blocks two chunks far. In the game they are lost when that chunk is made later, here always.
            Map<Long, Object> from = Math.abs(x - cx) > 1 || Math.abs(z - cz) > 1 ? spare : grounds;
            Object chunk = from.get(key(x, z));
            if (chunk == null) from.put(key(x, z), chunk = carved(x, z));
            return chunk;
        });
        Object biome = noiseBiome.invoke(source, (cx << 2) + 2, 2, (cz << 2) + 2), random = make(RN, new Class<?>[0]);
        long own = (Long) setDecorationSeed.invoke(random, seed, cx * 16, cz * 16);
        Object box = make(G + "structure.BoundingBox", new Class<?>[] { int.class, int.class, int.class, int.class }, cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15);
        Object pos = make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, cx, cz), section = method("net.minecraft.core.SectionPos", "of(" + L + "ChunkPos,int)").invoke(null, pos, 0);
        for (int s = 0; s < 10; s++) {
            List<?> kinds = structures(biome, s);
            for (int k = 0; structures && k < kinds.size(); k++) {
                setFeatureSeed.invoke(random, own, k, s);
                for (Object start : ((java.util.stream.Stream<?>) method(L + "StructureFeatureManager", "startsForFeature(net.minecraft.core.SectionPos," + SF + ")").invoke(starts, section, kinds.get(k))).toArray())
                    method(SS, "placeInChunk(" + L + "WorldGenLevel," + L + "StructureFeatureManager," + C + "ChunkGenerator,java.util.Random," + G + "structure.BoundingBox," + L + "ChunkPos)").invoke(start, g.region, starts, generator, random, box, pos);
            }
            if (features) for (int[] f : g.list()) if (f[0] == s) g.place(f);
        }
    }

    /** Makes the same areas as `area bench`. */
    static long bench(int side) throws Exception {
        long best = Long.MAX_VALUE;
        Method decorate = method(C + "ChunkGenerator", "applyBiomeDecoration(net.minecraft.server.level.WorldGenRegion," + L + "StructureFeatureManager)");
        for (int round = 0; round < 4; round++) {
            long[] spent = new long[5];
            for (int world = 0; world < 4; world++) {
                Area area = new Area(world * 977);
                int x0 = world * 300 - 500, z0 = world * 1000 - 700;
                area.plan(x0 - 3, z0 - 3, x0 + side + 2, z0 + side + 2);
                for (int from = x0 - 1; from <= x0 + side; from += STRIP) for (int z = z0 - 1; z <= z0 + side; z++) for (int x = from; x < from + STRIP && x <= x0 + side; x++) {
                    int cx = x, cz = z;
                    Ground g = area.new Ground(x, z, 2, (i, j) -> {
                        boolean far = Math.abs(i - cx) > 1 || Math.abs(j - cz) > 1;
                        Map<Long, Object> map = far ? area.spare : area.grounds;
                        if (!map.containsKey(key(i, j))) {
                            Object[] made = new Object[1];
                            area.chunk(i, j, far ? new long[4] : spent, made);
                            map.put(key(i, j), made[0]);
                        }
                        return map.get(key(i, j));
                    });
                    long t = System.nanoTime();
                    decorate.invoke(area.generator, g.region, area.starts);
                    spent[4] += System.nanoTime() - t;
                }
            }
            long sum = 0;
            for (long s : spent) sum += s;
            best = Math.min(best, sum / 4 / side / side);
        }
        return best;
    }

    public static void main(String[] a) throws Exception {
        PrintStream out = open(a[1], a[2]);
        prepare();
        registries = method("net.minecraft.core.RegistryAccess", "builtin()").invoke(null);
        templates = field("net.minecraft.server.MinecraftServer", "structureManager").get(server());
        if (a[0].equals("bench")) {
            out.println(bench(a.length > 3 ? Integer.parseInt(a[3]) : 32) + " ns for a finished chunk");
            return;
        }
        int x0 = Integer.parseInt(a[5]), z0 = Integer.parseInt(a[6]), w = Integer.parseInt(a[7]), h = Integer.parseInt(a[8]);
        String without = a.length > 9 ? a[9] : "";
        Area area = new Area(Long.parseLong(a[4]));
        if (!without.equals("structures")) area.plan(x0 - 3, z0 - 3, x0 + w + 2, z0 + h + 2);
        for (int from = x0 - 1; from <= x0 + w; from += STRIP)
            for (int z = z0 - 1; z <= z0 + h; z++) for (int x = from; x < from + STRIP && x <= x0 + w; x++) area.fill(x, z, !without.equals("structures"), !without.equals("features"));
        Object registry = field(L + "block.Block", "BLOCK_STATE_REGISTRY").get(null), at = make("net.minecraft.core.BlockPos$MutableBlockPos", new Class<?>[0]);
        Method id = method("net.minecraft.core.IdMapper", "getId(java.lang.Object)"), move = method("net.minecraft.core.BlockPos$MutableBlockPos", "set(int,int,int)");
        try (OutputStream file = new BufferedOutputStream(new FileOutputStream(a[3]))) {
            for (int cz = z0; cz < z0 + h; cz++) for (int cx = x0; cx < x0 + w; cx++) for (int i = 0; i < 65536; i++) {
                int n = (Integer) id.invoke(registry, blockAt.invoke(area.grounds.get(key(cx, cz)), move.invoke(at, cx * 16 + (i & 15), i >> 8, cz * 16 + (i >> 4 & 15))));
                file.write(n);
                file.write(n >> 8);
            }
        }
    }
}
