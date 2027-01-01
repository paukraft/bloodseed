import java.lang.reflect.*;

/**
 * Minecraft 1.6.4's own continent layer at its best: called directly, without reflection, and only for the wanted cells until
 * the first sea. Direct THREADS prints one process's share, since the game's cache allows one thread. run.sh adds them up.
 * Compiles only against the 1.6.4 server jar, whose names are `akq` for the layer and `ako` for the cache.
 */
public class Direct {
    public static void main(String[] a) throws Exception {
        akq layer = continents(); long[] seeds = Common.seeds(5000000);
        long three = 0, all = 0; double rate = 0;
        for (int round = 0; round < 12; round++) { // the first two warm up
            three = all = 0; long start = System.nanoTime();
            for (long seed : seeds) {
                layer.a(seed);
                int hit = 0;
                while (hit < 8) { ako.a(); if (layer.a(Common.CELLS[hit][0], Common.CELLS[hit][1], 1, 1)[0] == 0) break; hit++; }
                if (hit >= 3) three++;
                if (hit == 8) all++;
            }
            if (round >= 2) rate += seeds.length / Common.seconds(start) / 10;
        }
        System.out.printf("continents\tMinecraft 1.6.4, wanted cells only\t%s\t%.6g\tseeds\tone by one: %d with 3 cells, %d with 8%n", a[0], rate, three, all);
    }

    /** The first layer of a default world: the one without a parent. */
    static akq continents() throws Exception {
        for (Method m : akq.class.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers()) || m.getReturnType() != akq[].class) continue;
            Class<?> types = m.getParameterTypes()[1]; Object type = null;
            for (Field f : types.getDeclaredFields()) if (Modifier.isStatic(f.getModifiers()) && f.getType() == types) {
                f.setAccessible(true); Object one = f.get(null);
                for (Field n : types.getDeclaredFields()) if (n.getType() == String.class && !Modifier.isStatic(n.getModifiers())) { n.setAccessible(true); if ("default".equals(n.get(one))) type = one; }
            }
            Object layer = ((Object[]) m.invoke(null, 1L, type))[0];
            for (Object parent = layer; parent != null; ) {
                layer = parent; parent = null;
                for (Class<?> c = layer.getClass(); c != null; c = c.getSuperclass()) for (Field f : c.getDeclaredFields())
                    if (f.getType() == akq.class && parent == null) { f.setAccessible(true); parent = f.get(layer); }
            }
            return (akq) layer;
        }
        throw new IllegalStateException("not the 1.6.4 server");
    }
}
