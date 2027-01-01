import com.seedfinding.mcbiome.device.BiomeDevice;
import com.seedfinding.mcbiome.device.Restrictions;
import com.seedfinding.mcbiome.layer.IntBiomeLayer;
import com.seedfinding.mcbiome.layer.land.BaseBiomesLayer;
import com.seedfinding.mcbiome.layer.land.LandLayer;
import com.seedfinding.mcbiome.source.OverworldBiomeSource;
import com.seedfinding.mccore.version.MCVersion;

/** Times the Java library mc_biome of SeedFinding: Finder QUESTION. Its BiomeDevice searches seeds with the low bit trick. */
public class Finder {
    static final String TOOL = "mc_biome";
    static class Enough extends RuntimeException { Enough() { super(null, null, false, false); } }

    public static void main(String[] a) throws Exception {
        String q = a[0];
        if (q.startsWith("map")) Common.maps(q, TOOL, 50, reader(q.equals("map-1.6") ? MCVersion.v1_6_4 : MCVersion.v1_12_2, false, -80, -40, 160, 80), 160, 80);
        else if (q.equals("land")) Common.maps(q, TOOL, 50, reader(MCVersion.v1_6_4, true, -80, -48, 160, 96), 160, 96);
        else if (q.equals("continents")) {
            BiomeDevice d = new BiomeDevice(MCVersion.v1_6_4);
            for (int[] c : Common.CELLS) d.add(Restrictions.CONTINENT, c[0], c[1]);
            // The device starts with the first good low part of 25 bits and goes up through all seeds behind it.
            search(d, q, 25, 1L << 28);
        } else search(new BiomeDevice(MCVersion.v1_12_2).add(Restrictions.MUSHROOM, Common.MX, Common.MZ), q, 26, 1L << 18);
    }

    /** Runs until the device passes `highs` seeds behind the first low part. The device has no end of its own. */
    static void search(BiomeDevice d, String q, int bits, long highs) {
        long[] found = new long[3];
        long start = System.nanoTime();
        try {
            d.findSeeds(seed -> {
                if (seed >>> bits >= highs) { found[2] = seed >>> bits; throw new Enough(); }
                found[0]++; found[1] += seed;
            });
        } catch (Enough e) { /* the first seed past the end */ }
        double t = Common.seconds(start);
        String check = String.format("low part 1: %d seeds, sum %016x", found[0], found[1]);
        if (q.equals("mushroom")) Common.say(q, TOOL + " BiomeDevice", (found[0] + 1) / t, "hits", check, 0);
        // Good low parts are 130714 of 2^25, as counted by bench.c. The other seeds are ruled out by them.
        else Common.say(q, TOOL + " BiomeDevice", found[2] * (double) (1 << 25) / 130714 / t, "seeds", check, 0);
    }

    static Common.Maps reader(MCVersion v, boolean land, int x, int z, int w, int h) {
        return new Common.Maps() {
            public Object read(long seed) {
                OverworldBiomeSource s = new OverworldBiomeSource(v, seed);
                IntBiomeLayer layer = null;
                // 1.6 has land layers after the biomes too: the last one before the biomes is wanted.
                for (int i = 0; i < s.getLayers().size(); i++) {
                    IntBiomeLayer l = s.getLayer(i);
                    if (land && l instanceof LandLayer) layer = l;
                    if (l instanceof BaseBiomesLayer) { if (!land) layer = l; break; }
                }
                return layer.sample(x, 0, z, w, 1, h);
            }
            public int at(Object map, int i, int j) { return ((int[]) map)[i * h + j]; }
        };
    }
}
