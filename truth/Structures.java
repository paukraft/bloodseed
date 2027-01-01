import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Lets Mojang's own 1.16.5 classes decide where structures start and of which pieces they are made.
 *
 *   Structures golden JAR MAP OUT WORLDS SIDE SEED   a line for each start in SIDE x SIDE chunks of each world:
 *                                                    SEED CX CZ NAME PIECES HASH
 *   Structures pieces JAR MAP SEED CX CZ NAME        the pieces of one structure, and everything the game saves about them
 *   Structures blocks JAR MAP STARTS OUT EACH SEED   builds the structures of a list from `golden` or `rare`, at most EACH of a kind, each
 *                                                    alone on fresh ground, in up to 8 of its chunks: SEED SX SZ NAME CX CZ CHANGED HASH.
 *                                                    Before the chunks a line SEED SX SZ NAME SX SZ pieces HASH, where the hash goes over all pieces as above, and
 *                                                    before each chunk SEED SX SZ NAME CX CZ ground HASH for its ground, levelled by the structure, over the
 *                                                    names of all 65,536 blocks
 *   Structures diff JAR MAP SEED SX SZ NAME CX CZ    every block that a structure changes in and around a chunk
 *   Structures rare JAR MAP OUT WORLDS SEED          the chunks of all strongholds and of the mansions near the origin: SEED CX CZ NAME
 *   Structures lists JAR MAP                         the structures of every biome, and the grids they start on, as JSON
 *
 * The hash goes over lines `TYPE X0 Y0 Z0 X1 Y1 Z1`, in the order of the game.
 */
public class Structures extends Features {
    static Object registries, templates;
    static final String SF = G + "feature.StructureFeature", SP = G + "structure.StructurePiece", SS = G + "structure.StructureStart";

    Structures(long seed) throws Exception { super(seed); }

    /** The valid starts in a chunk by name. */
    Map<String, Object> starts(int cx, int cz) throws Exception {
        Object pos = make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, cx, cz);
        Object chunk = make(C + "ProtoChunk", new Class<?>[] { type(L + "ChunkPos"), type(C + "UpgradeData") }, pos, field(C + "UpgradeData", "EMPTY").get(null));
        Object level = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(L + "LevelAccessor") }, (p, m, a) -> {
            if (type(C + "ChunkAccess").isAssignableFrom(m.getReturnType())) return chunk;
            throw new UnsupportedOperationException(m.toString());
        });
        Object manager = make(L + "StructureFeatureManager", new Class<?>[] { type(L + "LevelAccessor"), type(G + "WorldGenSettings") }, level, null);
        method(C + "ChunkGenerator", "createStructures(net.minecraft.core.RegistryAccess," + L + "StructureFeatureManager," + C + "ChunkAccess," + G + "structure.templatesystem.StructureManager,long)").invoke(generator, registries, manager, chunk, templates, seed);
        Map<String, Object> out = new TreeMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) method(C + "ProtoChunk", "getAllStarts()").invoke(chunk)).entrySet())
            if ((Boolean) method(SS, "isValid()").invoke(e.getValue())) out.put((String) method(SF, "getFeatureName()").invoke(e.getKey()), e.getValue());
        for (Object s : out.values()) for (Object p : (List<?>) method(SS, "getPieces()").invoke(s))
            if (type(G + "structure.PoolElementStructurePiece").isInstance(p)) renew(field(G + "structure.PoolElementStructurePiece", "element").get(p));
        return out;
    }

    static final Set<Object> renewed = Collections.newSetFromMap(new IdentityHashMap<>());

    /** Trees and plants in villages are features too, and keep their lists from one village to the next. Here they start anew: see `fresh`. */
    static void renew(Object element) throws Exception {
        String pools = G + "feature.structures.";
        if (type(pools + "ListPoolElement").isInstance(element)) for (Object e : (List<?>) field(pools + "ListPoolElement", "elements").get(element)) renew(e);
        if (!type(pools + "FeaturePoolElement").isInstance(element) || !renewed.add(element)) return;
        Object feature = ((java.util.function.Supplier<?>) field(pools + "FeaturePoolElement", "feature").get(element)).get();
        java.util.function.Supplier<Object> s = () -> { try { return fresh(feature); } catch (Exception e) { throw new IllegalStateException(e); } };
        set(element, pools + "FeaturePoolElement", "feature", s);
    }

    /** Lets the game know of one structure only, in every chunk that it touches. */
    void only(Object start) throws Exception {
        int sx = (Integer) method(SS, "getChunkX()").invoke(start), sz = (Integer) method(SS, "getChunkZ()").invoke(start);
        Object[] chunks = new Object[2];
        for (int k = 0; k < 2; k++) chunks[k] = make(C + "ProtoChunk", new Class<?>[] { type(L + "ChunkPos"), type(C + "UpgradeData") }, make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, sx, sz), field(C + "UpgradeData", "EMPTY").get(null));
        Object kind = method(SS, "getFeature()").invoke(start);
        method(C + "ProtoChunk", "setStartForFeature(" + SF + "," + SS + ")").invoke(chunks[1], kind, start);
        method(C + "ProtoChunk", "addReferenceForFeature(" + SF + ",long)").invoke(chunks[1], kind, method(L + "ChunkPos", "asLong(int,int)").invoke(null, sx, sz));
        Object found = field(C + "ChunkStatus", "STRUCTURE_STARTS").get(null);
        Object level = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { type(L + "LevelAccessor") }, (p, m, a) -> {
            if (!type(C + "ChunkAccess").isAssignableFrom(m.getReturnType())) throw new UnsupportedOperationException(m.toString());
            return chunks[a.length > 2 && a[2] == found || touches(start, (Integer) a[0], (Integer) a[1]) ? 1 : 0];
        });
        Object settings = unsafe.allocateInstance(type(G + "WorldGenSettings"));
        unsafe.putBoolean(settings, unsafe.objectFieldOffset(field(G + "WorldGenSettings", "generateFeatures")), true);
        starts = make(L + "StructureFeatureManager", new Class<?>[] { type(L + "LevelAccessor"), type(G + "WorldGenSettings") }, level, settings);
    }

    static boolean touches(Object start, int cx, int cz) throws Exception {
        return (Boolean) method(G + "structure.BoundingBox", "intersects(int,int,int,int)").invoke(method(SS, "getBoundingBox()").invoke(start), cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15);
    }

    /** Whether a piece reaches into a chunk. */
    static boolean built(Object start, int cx, int cz) throws Exception {
        for (Object p : (List<?>) method(SS, "getPieces()").invoke(start))
            if ((Boolean) method(G + "structure.BoundingBox", "intersects(int,int,int,int)").invoke(field(SP, "boundingBox").get(p), cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15)) return true;
        return false;
    }

    /** Builds the part of a structure in the middle chunk, like the game does before the features of the same step. */
    void build(Ground g, Object start) throws Exception {
        Object biome = noiseBiome.invoke(source, (g.cx << 2) + 2, 2, (g.cz << 2) + 2), random = make(RN, new Class<?>[0]), kind = method(SS, "getFeature()").invoke(start);
        long own = (Long) setDecorationSeed.invoke(random, seed, g.cx * 16, g.cz * 16);
        Object box = make(G + "structure.BoundingBox", new Class<?>[] { int.class, int.class, int.class, int.class }, g.cx * 16, g.cz * 16, g.cx * 16 + 15, g.cz * 16 + 15);
        for (int s = 0; s < 10; s++) {
            int k = structures(biome, s).indexOf(kind);
            if (k < 0) continue;
            setFeatureSeed.invoke(random, own, k, s);
            method(SS, "placeInChunk(" + L + "WorldGenLevel," + L + "StructureFeatureManager," + C + "ChunkGenerator,java.util.Random," + G + "structure.BoundingBox," + L + "ChunkPos)")
                .invoke(start, g.region, starts, generator, random, box, make(L + "ChunkPos", new Class<?>[] { int.class, int.class }, g.cx, g.cz));
        }
    }

    static String describe(Object start, boolean all) throws Exception {
        StringBuilder out = new StringBuilder();
        Object types = field("net.minecraft.core.Registry", "STRUCTURE_PIECE").get(null);
        for (Object p : (List<?>) method(SS, "getPieces()").invoke(start)) {
            out.append(method("net.minecraft.core.Registry", "getKey(java.lang.Object)").invoke(types, field(SP, "type").get(p)).toString().replace("minecraft:", ""));
            Object box = field(SP, "boundingBox").get(p);
            for (String n : new String[] { "x0", "y0", "z0", "x1", "y1", "z1" }) out.append(' ').append(field(G + "structure.BoundingBox", n).get(box));
            if (all) out.append(' ').append(method(SP, "createTag()").invoke(p));
            out.append('\n');
        }
        return out.toString();
    }

    public static void main(String[] a) throws Exception {
        PrintStream out = open(a[1], a[2]);
        prepare();
        registries = method("net.minecraft.core.RegistryAccess", "builtin()").invoke(null);
        templates = field("net.minecraft.server.MinecraftServer", "structureManager").get(server());
        if (a[0].equals("diff")) {
            Structures w = new Structures(Long.parseLong(a[3]));
            int sx = Integer.parseInt(a[4]), sz = Integer.parseInt(a[5]), cx = Integer.parseInt(a[7]), cz = Integer.parseInt(a[8]);
            Object start = w.starts(sx, sz).get(a[6]);
            w.only(start);
            Ground g = w.new Ground(cx, cz, 2);
            String[][] before = g.read();
            w.build(g, start);
            out.print(changes(before, g.read(), new int[1]));
            return;
        }
        if (a[0].equals("blocks")) {
            Random random = new Random(Long.parseLong(a[6]));
            List<String> lines = new ArrayList<>(java.nio.file.Files.readAllLines(java.nio.file.Paths.get(a[3])));
            Collections.shuffle(lines, random);
            Map<String, Integer> seen = new TreeMap<>();
            try (PrintWriter file = new PrintWriter(new BufferedWriter(new FileWriter(a[4])))) {
                for (String line : lines) {
                    String[] f = line.split(" ");
                    if (f.length < 4 || seen.merge(f[3], 1, Integer::sum) > Integer.parseInt(a[5])) continue;
                    String name = f[0] + " " + f[1] + " " + f[2] + " " + f[3] + " ";
                    Structures w = new Structures(Long.parseLong(f[0]));
                    int sx = Integer.parseInt(f[1]), sz = Integer.parseInt(f[2]);
                    Object start = w.starts(sx, sz).get(f[3]);
                    w.only(start);
                    List<int[]> places = new ArrayList<>();
                    for (int z = sz - 12; z <= sz + 12; z++) for (int x = sx - 12; x <= sx + 12; x++) if (touches(start, x, z)) places.add(new int[] { x, z });
                    file.printf("%s%d %d pieces %016x%n", name, sx, sz, hash(new String[] { describe(start, false) }));
                    Collections.shuffle(places, random);
                    // Two of the chunks may have no piece. There the ground can still be levelled.
                    List<int[]> chosen = new ArrayList<>();
                    for (int[] at : places) if (chosen.size() < 6 && built(start, at[0], at[1])) chosen.add(at);
                    for (int[] at : places) if (chosen.size() < 8 && !chosen.contains(at)) chosen.add(at);
                    for (int[] at : chosen) {
                        // Some structures remember the height of the ground where they were first built, so each chunk gets a new one.
                        Object again = w.starts(sx, sz).get(f[3]);
                        w.only(again);
                        Ground g = w.new Ground(at[0], at[1], 2);
                        String[][] before = g.read();
                        file.printf("%s%d %d ground %016x%n", name, at[0], at[1], hash(before[4]));
                        w.build(g, again);
                        int[] count = new int[1];
                        String text = changes(before, g.read(), count);
                        file.printf("%s%d %d %d %016x%n", name, at[0], at[1], count[0], hash(new String[] { text }));
                    }
                    file.flush();
                }
            }
            out.println(seen);
            return;
        }
        if (a[0].equals("rare")) {
            Random random = new Random(Long.parseLong(a[5]));
            Object mansion = field(SF, "WOODLAND_MANSION").get(null), grid = method(G + "StructureSettings", "getConfig(" + SF + ")").invoke(method(C + "ChunkGenerator", "getSettings()").invoke(new Structures(0).generator), mansion);
            Method candidate = method(SF, "getPotentialFeatureChunk(" + G + "feature.configurations.StructureFeatureConfiguration,long," + G + "WorldgenRandom,int,int)");
            try (PrintWriter file = new PrintWriter(a[3])) {
                for (int n = 0; n < Integer.parseInt(a[4]); n++) {
                    long seed = random.nextLong();
                    Structures w = new Structures(seed);
                    method(C + "ChunkGenerator", "generateStrongholds()").invoke(w.generator);
                    Field px = field(L + "ChunkPos", "x"), pz = field(L + "ChunkPos", "z");
                    for (Object p : (List<?>) field(C + "ChunkGenerator", "strongholdPositions").get(w.generator)) file.println(seed + " " + px.get(p) + " " + pz.get(p) + " stronghold");
                    for (int i = -12; i < 12; i++) for (int j = -12; j < 12; j++) {
                        Object p = candidate.invoke(mansion, grid, seed, make(RN, new Class<?>[0]), i * 80, j * 80);
                        if (w.starts((Integer) px.get(p), (Integer) pz.get(p)).containsKey("mansion")) file.println(seed + " " + px.get(p) + " " + pz.get(p) + " mansion");
                    }
                }
            }
            return;
        }
        if (a[0].equals("lists")) {
            String plan = B + "BiomeGenerationSettings", made = G + "feature.ConfiguredStructureFeature";
            Class<?> ops = Class.forName("com.mojang.serialization.DynamicOps", true, loader);
            Object json = Class.forName("com.mojang.serialization.JsonOps", true, loader).getField("INSTANCE").get(null);
            Method encode = Class.forName("com.mojang.serialization.Encoder", true, loader).getMethod("encodeStart", ops, Object.class);
            for (Object b : (Iterable<?>) biomes) for (Object s : (List<?>) field(plan, "structureStarts").get(field(B + "Biome", "generationSettings").get(b))) {
                Object r = encode.invoke(field(made, "DIRECT_CODEC").get(null), json, ((java.util.function.Supplier<?>) s).get());
                out.println("biome " + biomeKey.invoke(biomes, b) + " " + ((Optional<?>) r.getClass().getMethod("result").invoke(r)).get());
            }
            Object all = encode.invoke(field(G + "StructureSettings", "CODEC").get(null), json, method(G + "NoiseGeneratorSettings", "structureSettings()").invoke(settings));
            out.println("grids " + ((Optional<?>) all.getClass().getMethod("result").invoke(all)).get());
            return;
        }
        if (a[0].equals("pieces")) {
            out.print(describe(new Structures(Long.parseLong(a[3])).starts(Integer.parseInt(a[4]), Integer.parseInt(a[5])).get(a[6]), true));
            return;
        }
        Random random = new Random(Long.parseLong(a[6]));
        Map<String, Integer> seen = new TreeMap<>();
        try (PrintWriter file = new PrintWriter(new BufferedWriter(new FileWriter(a[3])))) {
            for (int n = 0; n < Integer.parseInt(a[4]); n++) {
                long seed = random.nextLong();
                Structures w = new Structures(seed);
                int side = Integer.parseInt(a[5]), far = n % 3 == 0 ? 1 : n % 3 == 1 ? 3000 : 1800000, x = random.nextInt(2 * far) - far - side / 2, z = random.nextInt(2 * far) - far - side / 2;
                for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) for (Map.Entry<String, Object> e : w.starts(x + i, z + j).entrySet()) {
                    String text = describe(e.getValue(), false);
                    file.printf("%d %d %d %s %d %016x%n", seed, x + i, z + j, e.getKey(), text.split("\n").length, hash(new String[] { text }));
                    seen.merge(e.getKey(), 1, Integer::sum);
                }
            }
        }
        out.println(seen);
    }
}
