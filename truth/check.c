/* Runs cubiomes on the cases of golden files and reports every difference to the real game.
 *   check VERSION FILE...
 * Prints one line per layer, and the first differing cell of each failing case. */
#include "generator.h"
#include "util.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static const struct { const char *name; int id; } LAYERS[] = {
    {"continent", L_CONTINENT_4096}, {"zoom:2048", L_ZOOM_2048}, {"land:2048", L_LAND_2048},
    {"zoom:1024", L_ZOOM_1024}, {"land:1024", L_LAND_1024_A}, {"land:1024b", L_LAND_1024_B},
    {"land:1024c", L_LAND_1024_C}, {"island:1024", L_ISLAND_1024}, {"snow:1024", L_SNOW_1024},
    {"land:1024d", L_LAND_1024_D}, {"cool:1024", L_COOL_1024}, {"heat:1024", L_HEAT_1024},
    {"special:1024", L_SPECIAL_1024}, {"zoom:512", L_ZOOM_512}, {"land:512", L_LAND_512},
    {"zoom:256", L_ZOOM_256}, {"land:256", L_LAND_256}, {"mushroom:256", L_MUSHROOM_256},
    {"deepocean:256", L_DEEP_OCEAN_256}, {"biome:256", L_BIOME_256}, {"bamboo:256", L_BAMBOO_256},
    {"zoom:128", L_ZOOM_128}, {"zoom:64", L_ZOOM_64}, {"edge:64", L_BIOME_EDGE_64},
    {"hills:64", L_HILLS_64}, {"sunflower:64", L_SUNFLOWER_64}, {"zoom:32", L_ZOOM_32},
    {"land:32", L_LAND_32}, {"shore:32", L_SHORE_16 /* 1.0 reuses this slot */}, {"zoom:16", L_ZOOM_16},
    {"shore:16", L_SHORE_16}, {"swampriver:16", L_SWAMP_RIVER_16}, {"zoom:8", L_ZOOM_8},
    {"zoom:4", L_ZOOM_4}, {"smooth:4", L_SMOOTH_4}, {"rivermix:4", L_RIVER_MIX_4},
    {"oceanmix:4", L_OCEAN_MIX_4}, {"voronoi:1", L_VORONOI_1},
};
enum { N = sizeof LAYERS / sizeof *LAYERS };

static uint64_t hash(const int *v, size_t n)
{
    uint64_t h = 0xcbf29ce484222325ULL;
    for (size_t i = 0; i < n; i++)
    {
        h = (h ^ (v[i] & 255)) * 0x100000001b3ULL;
        h = (h ^ (v[i] >> 8 & 255)) * 0x100000001b3ULL;
    }
    return h;
}

int main(int argc, char **argv)
{
    int mc = argc > 2 ? str2mc(argv[1]) : MC_UNDEF;
    if (mc == MC_UNDEF) { fprintf(stderr, "usage: check VERSION FILE...\n"); return 2; }
    static LayerStack g;
    long cases[N] = {0}, bad[N] = {0}, cells[N] = {0}, all = 0, wrong = 0;
    static char line[1 << 16];

    for (int a = 2; a < argc; a++)
    {
        FILE *f = fopen(argv[a], "r");
        if (!f) { perror(argv[a]); return 2; }
        for (int no = 1; fgets(line, sizeof line, f); no++)
        {
            char name[32], kind[8];
            int64_t seed;
            int x, z, w, h, at, i, k;
            if (sscanf(line, "%" SCNd64 " %31s %d %d %d %d %7s%n", &seed, name, &x, &z, &w, &h, kind, &at) != 7)
            { fprintf(stderr, "%s:%d: cannot read\n", argv[a], no); return 2; }
            for (i = 0; i < N && strcmp(name, LAYERS[i].name); i++);
            if (i == N) { fprintf(stderr, "%s:%d: unknown layer %s\n", argv[a], no, name); return 2; }

            // A fresh stack per case: setLayerSeed only seeds the layers above the one it is given.
            setupLayerStack(&g, mc, 0);
            Layer *l = &g.layers[LAYERS[i].id];
            setLayerSeed(l, (uint64_t)seed);
            int *v = calloc(getMinLayerCacheSize(l, w, h), sizeof(int));
            if (!l->getMap || genArea(l, v, x, z, w, h)) { fprintf(stderr, "%s:%d: cubiomes has no %s\n", argv[a], no, name); return 2; }

            int fail = 0;
            if (!strcmp(kind, "raw"))
            {
                char *s = line + at;
                for (k = 0; k < w * h; k++)
                {
                    char *e;
                    int want = strtol(s, &e, 10);
                    if (e == s) { fprintf(stderr, "%s:%d: too few values\n", argv[a], no); return 2; }
                    s = e;
                    if (want != v[k] && !fail++)
                        printf("DIFF %s seed %" PRId64 " %s cell (%d, %d): game %d, cubiomes %d\n", argv[1], seed, name, x + k % w, z + k / w, want, v[k]);
                }
            }
            else
            {
                uint64_t want = strtoull(line + at, NULL, 16);
                if (want != hash(v, (size_t)w * h))
                {
                    fail = 1;
                    printf("DIFF %s seed %" PRId64 " %s region %d %d %d %d: hash differs\n", argv[1], seed, name, x, z, w, h);
                }
            }
            free(v);
            cases[i]++, cells[i] += (long)w * h, bad[i] += fail != 0;
        }
        fclose(f);
    }
    for (int i = 0; i < N; i++)
        if (cases[i])
        {
            printf("%-8s%-15s%6ld cases %9ld cells %5ld cases differ\n", argv[1], LAYERS[i].name, cases[i], cells[i], bad[i]);
            all += cases[i], wrong += bad[i];
        }
    printf("%-8s%-15s%6ld cases, %ld differ\n", argv[1], "total", all, wrong);
    return wrong != 0;
}
