/** Times Mojang's own layer classes: Bench VERSION JAR QUESTION. Truth.java finds the classes in the jar. */
public class Bench {
    public static void main(String[] a) throws Exception {
        Truth t = new Truth(a[0], a[1]);
        String q = a[2], tool = "Minecraft " + a[0];
        Object[] world = t.world(1);
        Object layer = world[t.names.indexOf(q.equals("continents") ? "continent" : q.equals("land") ? "land:256" : "biome:256")];
        if (q.startsWith("map")) Common.maps(q, tool, 2000, reader(t, layer, -80, -40, 160, 80), 160, 80);
        else if (q.equals("land")) Common.maps(q, tool, 2000, reader(t, layer, -80, -48, 160, 96), 160, 96);
        else if (q.equals("continents")) {
            long[] seeds = Common.seeds(5000000); long three = 0, all = 0;
            for (int warm = 200000; warm >= 0; warm -= 200000) { // the second pass counts
                int n = warm > 0 ? warm : seeds.length; three = all = 0;
                long start = System.nanoTime();
                for (int i = 0; i < n; i++) {
                    int[] v = read(t, layer, seeds[i], -3, -2, 8, 4);
                    int hit = 0; while (hit < 8 && v[(Common.CELLS[hit][1] + 2) * 8 + Common.CELLS[hit][0] + 3] != 0) hit++;
                    if (hit >= 3) three++;
                    if (hit == 8) all++;
                }
                if (warm == 0) Common.say(q, tool, n / Common.seconds(start), "seeds", "one by one: " + three + " with 3 cells, " + all + " with 8", 0);
            }
        } else {
            for (int warm = 50000; warm >= 0; warm -= 50000) {
                int n = warm > 0 ? warm : 1 << 19; long found = 0, sum = 0, start = System.nanoTime();
                for (long seed = 0; seed < n; seed++) if (read(t, layer, seed, Common.MX, Common.MZ, 1, 1)[0] == 14) { found++; sum += seed; }
                if (warm == 0) Common.say(q, tool, found / Common.seconds(start), "hits", String.format("one by one: %d seeds, sum %016x", found, sum), 0);
            }
        }
    }

    /** Sets the seed of a layer and all below it and reads a region, as the game does. */
    static int[] read(Truth t, Object layer, long seed, int x, int z, int w, int h) throws Exception {
        t.initialise.invoke(layer, seed);
        t.cacheReset.invoke(null);
        return (int[]) t.read.invoke(layer, x, z, w, h);
    }

    static Common.Maps reader(Truth t, Object layer, int x, int z, int w, int h) {
        return new Common.Maps() {
            public Object read(long seed) throws Exception { return Bench.read(t, layer, seed, x, z, w, h); }
            public int at(Object map, int i, int j) { return ((int[]) map)[j * w + i]; }
        };
    }
}
