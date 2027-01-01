import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Lets Mojang's own 1.16.5 classes decide where structures start and of which pieces they are made.
 *
 *   Structures golden JAR MAP OUT WORLDS SIDE SEED   a line for each start in SIDE x SIDE chunks of each world:
 *                                                    SEED CX CZ NAME PIECES HASH
 *   Structures pieces JAR MAP SEED CX CZ NAME        the pieces of one structure, and everything the game saves about them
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
        return out;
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
