/** What the two Java benchmarks share: the questions, the checks and the output of bench.c. */
class Common {
    static final int[][] CELLS = {{-3,-2},{-3,-1},{-2,1},{1,-2},{2,-2},{3,-2},{1,1},{4,1}};
    static final int MX = 10, MZ = -5;

    /** One reader of maps. `at` gives cell x, z counted from the corner. */
    interface Maps { Object read(long seed) throws Exception; int at(Object map, int x, int z); }

    static long[] seeds(int n) {
        long[] all = new long[n]; long s = 1;
        for (int i = 0; i < n; i++) all[i] = s = s * 6364136223846793005L + 1442695040888963407L;
        return all;
    }

    /** Compares the first 200 seeds, which also warms up the JVM, then times `n` maps. */
    static void maps(String q, String tool, int n, Maps m, int w, int h) throws Exception {
        long[] seeds = seeds(Math.max(n, 200)); long check = 0, touch = 0;
        for (int i = 0; i < 200; i++) check += hash(m, m.read(seeds[i]), w, h, q.equals("land"));
        long t = System.nanoTime();
        for (int i = 0; i < n; i++) touch += m.at(m.read(seeds[i]), i % w, 0);
        say(q, tool, n / seconds(t), "maps", String.format("%016x", check), touch);
    }

    private static long hash(Maps m, Object map, int w, int h, boolean land) {
        long a = 0;
        if (!land) { for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) a = a * 31 + m.at(map, x, z); return a; }
        for (int word = 0; word * 64 < w; word++) for (int z = 0; z < h; z++) {
            long bits = 0;
            for (int x = word * 64; x < w && x < word * 64 + 64; x++) if (m.at(map, x, z) != 0) bits |= 1L << x;
            a = (a ^ bits) * 0x100000001b3L;
        }
        return a;
    }

    static double seconds(long since) { return (System.nanoTime() - since) / 1e9; }

    static void say(String q, String tool, double rate, String unit, String check, long touch) {
        if (touch == 1) System.err.println();
        System.out.printf("%s\t%s\t1\t%.6g\t%s\t%s%n", q, tool, rate, unit, check);
    }
}
