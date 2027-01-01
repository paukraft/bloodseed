// Times cubiomes on the questions of README.md: bench QUESTION WAY THREADS
// Prints: question, tool, threads, how many per second, unit, check. Equal checks mean equal answers.
#include "finders.h"
#include <omp.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

typedef uint64_t u64;
enum { CELLS = 8, CHECK = 1 << 28, BLOCK = 4096 };
static const int CELL[CELLS][2] = {{-3,-2},{-3,-1},{-2,1},{1,-2},{2,-2},{3,-2},{1,1},{4,1}};
static const int MX = 10, MZ = -5;

static u64 next_seed(u64 *s) { return *s = *s * 6364136223846793005ULL + 1442695040888963407ULL; }
static int *buffer(Layer *l, int w, int h) { return malloc(sizeof(int) * getMinLayerCacheSize(l, w, h)); }
static void say(const char *q, const char *tool, int threads, double rate, const char *unit, const char *check) {
    printf("%s\tcubiomes%s\t%d\t%.6g\t%s\t%s\n", q, tool, threads, rate, unit, check);
}

// Maps of w x h cells: the biomes, or for 1.6 the bit mask of everything but open ocean, laid out as in land.blood.
static u64 hash_map(const int *v, int w, int h, int land) {
    u64 a = 0;
    if (!land) { for (int i = 0; i < w * h; i++) a = a * 31 + v[i]; return a; }
    for (int word = 0; word * 64 < w; word++) for (int z = 0; z < h; z++) {
        u64 bits = 0;
        for (int x = word * 64; x < w && x < word * 64 + 64; x++) bits |= (u64)(v[z * w + x] != ocean) << (x & 63);
        a = (a ^ bits) * 0x100000001b3ULL;
    }
    return a;
}
static void maps(const char *q, int mc, int layer, int x, int z, int w, int h, int threads) {
    enum { N = 2000, CHECKED = 200 };
    const int TIMES = 8 * threads;
    static u64 seeds[N];
    u64 s = 1, check = 0, touch = 0;
    for (int i = 0; i < N; i++) seeds[i] = next_seed(&s);
    double t = 0;
    #pragma omp parallel num_threads(threads) reduction(+:check, touch)
    {
        LayerStack g; setupLayerStack(&g, mc, 0);
        Layer *l = &g.layers[layer]; int *v = buffer(l, w, h);
        #pragma omp for schedule(static)
        for (int i = 0; i < CHECKED; i++) { setLayerSeed(l, seeds[i]); genArea(l, v, x, z, w, h); check += hash_map(v, w, h, layer == L_LAND_256); }
        #pragma omp single
        t = omp_get_wtime();
        #pragma omp for schedule(dynamic, 16)
        for (int i = 0; i < N * TIMES; i++) { setLayerSeed(l, seeds[i % N]); genArea(l, v, x, z, w, h); touch += v[i % (w * h)]; }
        free(v);
    }
    t = omp_get_wtime() - t;
    char c[64]; sprintf(c, "%016llx", (unsigned long long)check);
    say(q, touch == 1 ? " " : "", threads, N * TIMES / t, "maps", c);
}

// Continents: one seed after the other, as the window of cells the library makes.
static void continents_normal(int threads) {
    enum { N = 5000000 };
    u64 *seeds = malloc(sizeof(u64) * N), s = 1; long three = 0, all = 0;
    for (int i = 0; i < N; i++) seeds[i] = next_seed(&s);
    double t = omp_get_wtime();
    #pragma omp parallel num_threads(threads) reduction(+:three, all)
    {
        LayerStack g; setupLayerStack(&g, MC_1_6_4, 0);
        Layer *l = &g.layers[L_CONTINENT_4096]; int *v = buffer(l, 8, 4);
        #pragma omp for
        for (int i = 0; i < N; i++) {
            setLayerSeed(l, seeds[i]); genArea(l, v, -3, -2, 8, 4);
            int hit = 0; while (hit < CELLS && v[(CELL[hit][1] + 2) * 8 + CELL[hit][0] + 3]) hit++;
            three += hit >= 3; all += hit == CELLS;
        }
    }
    t = omp_get_wtime() - t;
    char c[64]; sprintf(c, "one by one: %ld with 3 cells, %ld with 8", three, all);
    say("continents", "", threads, N / t, "seeds", c);
}

// The same without the library's window: only the wanted cells are drawn, and the first sea ends it.
static void continents_cells(int threads) {
    enum { N = 5000000 };
    const int TIMES = 20 * threads;
    u64 *seeds = malloc(sizeof(u64) * N), s = 1; long three = 0, all = 0;
    for (int i = 0; i < N; i++) seeds[i] = next_seed(&s);
    LayerStack g; setupLayerStack(&g, MC_1_6_4, 0); const u64 ls = g.layers[L_CONTINENT_4096].layerSalt;
    double t = omp_get_wtime();
    #pragma omp parallel for num_threads(threads) reduction(+:three, all)
    for (long i = 0; i < (long)N * TIMES; i++) {
        u64 st = getStartSeed(seeds[i % N], ls);
        int hit = 0; while (hit < CELLS && mcFirstIsZero(getChunkSeed(st, CELL[hit][0], CELL[hit][1]), 10)) hit++;
        three += hit >= 3; all += hit == CELLS;
    }
    t = omp_get_wtime() - t;
    char c[64]; sprintf(c, "one by one: %ld with 3 cells, %ld with 8", three / TIMES, all / TIMES);
    say("continents", ", wanted cells only", threads, (double)N * TIMES / t, "seeds", c);
}

// The low bit trick: a draw of 10 is even or odd by the low 25 bits of the seed alone, so only one in 256 low parts can
// have all eight cells. Gives the k-th good low part and, on the first call, the share of good ones.
static u64 salt;
static int low_fits(u64 low) {
    u64 s = getStartSeed(low, salt);
    for (int c = 0; c < CELLS; c++) if (getChunkSeed(s, CELL[c][0], CELL[c][1]) >> 24 & 1) return 0;
    return 1;
}
// Keeps the start seeds in `s` that draw 0 at a cell, given that the draw is even.
static int keep(u64 *restrict s, int n, int c) {
    static const u64 INV5 = 0xcccccccccccccccdULL, LIMIT = 0x7fffffffffffffffULL / 5;
    unsigned char ok[BLOCK];
    const u64 x = CELL[c][0], z = CELL[c][1];
    for (int i = 0; i < n; i++) {
        u64 a = mcStepSeed(mcStepSeed(mcStepSeed(s[i] + x, z), x), z);
        ok[i] = (u64)((int64_t)a >> 24) * INV5 + LIMIT <= 2 * LIMIT;
    }
    int m = 0;
    for (int i = 0; i < n; i++) { s[m] = s[i]; m += ok[i]; }
    return m;
}
static void continents_filter(int wide, int threads) {
    LayerStack g; setupLayerStack(&g, MC_1_6_4, 0); salt = g.layers[L_CONTINENT_4096].layerSalt;
    const u64 HIGHS = wide ? 1ULL << 30 : CHECK;
    long good = 0; u64 *lows = malloc(sizeof(u64) * threads); int have = 0;
    for (u64 low = 0; low < 1 << 25; low++) if (low_fits(low)) { good++; if (have < threads) lows[have++] = low; }
    long found = 0, checked = 0; u64 sum = 0;
    double t = omp_get_wtime();
    #pragma omp parallel for num_threads(threads) reduction(+:found, checked, sum)
    for (int k = 0; k < threads; k++) {
        u64 low = lows[k];
        if (!wide) {
            for (u64 h = 0; h < HIGHS; h++) {
                u64 seed = low | h << 25, s = getStartSeed(seed, salt);
                int c = 0; while (c < CELLS && mcFirstIsZero(getChunkSeed(s, CELL[c][0], CELL[c][1]), 10)) c++;
                if (c == CELLS) { found++; if (!k) { checked++; sum += seed; } }
            }
        } else {
            u64 s[BLOCK];
            for (u64 h = 0; h < HIGHS; h += BLOCK) {
                for (int i = 0; i < BLOCK; i++) s[i] = getStartSeed(low | (h + i) << 25, salt);
                int n = BLOCK; for (int c = 0; c < CELLS && n; c++) n = keep(s, n, c);
                if (!n) continue;
                found += n;
                // The vectors lost the seeds. Hits are rare, so look again.
                if (!k && h < CHECK) for (int i = 0; i < BLOCK; i++) {
                    u64 seed = low | (h + i) << 25, start = getStartSeed(seed, salt);
                    for (int j = 0; j < n; j++) if (s[j] == start) { checked++; sum += seed; }
                }
            }
        }
    }
    t = omp_get_wtime() - t;
    char c[96]; sprintf(c, "low part 1: %ld seeds, sum %016llx", checked, (unsigned long long)sum);
    say("continents", wide ? " + low bit filter, vectors" : " + low bit filter", threads, threads * (double)HIGHS * (1 << 25) / good / t, "seeds", c);
    fprintf(stderr, "good low parts %ld of 2^25, found %ld\n", good, found);
}

// A mushroom island at one cell of 256 blocks, 1.12: by making the cell, with the library's own biome filter, or with that
// filter after a look at the one draw that matters, over seeds whose low bits allow it. How many of those have the island
// depends on the low 26 bits, from 3 to 12 %, so the last way is timed over 64 of them for every thread.
enum { NORMAL, FILTER, SEARCH };
static void mushroom(int way, int threads) {
    const int filter = way == FILTER;
    const u64 N = filter ? 1 << 20 : way == SEARCH ? 1 << 22 : 1 << 19, PREFIX = filter ? 1 << 18 : 1 << 19;
    const int wanted[] = {mushroom_fields}; BiomeFilter bf;
    setupBiomeFilter(&bf, MC_1_12_2, BF_APPROX, wanted, 1, 0, 0, 0, 0);
    LayerStack g0; setupLayerStack(&g0, MC_1_12_2, 0); const u64 ms = g0.layers[L_MUSHROOM_256].layerSalt;
    long found = 0, checked = 0; u64 sum = 0, first = 0, *lows = malloc(sizeof(u64) * 64 * threads); int have = 0;
    // A draw of 100 shows its two low bits in the low 26 bits of the seed.
    #define FITS(low) (!(getChunkSeed(getStartSeed(low, ms), MX, MZ) >> 24 & 3))
    while (!FITS(first)) first++;
    for (u64 k = 1; have < 64 * threads; k++) { u64 low = k * 0x9e3779b1 & ((1 << 26) - 1); if (FITS(low)) lows[have++] = low; }
    if (filter) {
        LayerStack g; setupLayerStack(&g, MC_1_12_2, 0);
        for (u64 h = 0; h < PREFIX; h++) {
            u64 seed = first | h << 26;
            if (mcFirstIsZero(getChunkSeed(getStartSeed(seed, ms), MX, MZ), 100) && checkForBiomesAtLayer(&g, &g.layers[L_BIOME_256], NULL, seed, MX, MZ, 1, 1, &bf) > 0) { checked++; sum += seed; }
        }
    }
    double t = omp_get_wtime();
    #pragma omp parallel num_threads(threads) reduction(+:found, checked, sum)
    {
        LayerStack g; setupLayerStack(&g, MC_1_12_2, 0);
        Layer *l = &g.layers[L_BIOME_256]; int *v = buffer(l, 1, 1);
        if (filter) {
            #pragma omp for
            for (int k = 0; k < 64 * threads; k++) for (u64 h = 0; h < N; h++) {
                u64 seed = lows[k] | h << 26;
                if (!mcFirstIsZero(getChunkSeed(getStartSeed(seed, ms), MX, MZ), 100)) continue;
                if (checkForBiomesAtLayer(&g, l, NULL, seed, MX, MZ, 1, 1, &bf) > 0) found++;
            }
        } else {
            #pragma omp for
            for (u64 seed = 0; seed < N; seed++) {
                int hit;
                if (way == SEARCH) hit = checkForBiomesAtLayer(&g, l, NULL, seed, MX, MZ, 1, 1, &bf) > 0;
                else { setLayerSeed(l, seed); genArea(l, v, MX, MZ, 1, 1); hit = v[0] == mushroom_fields; }
                if (hit) { found++; if (seed < PREFIX) { checked++; sum += seed; } }
            }
        }
    }
    t = omp_get_wtime() - t;
    char c[96]; sprintf(c, "%s: %ld seeds, sum %016llx", filter ? "low part 1" : "one by one", checked, (unsigned long long)sum);
    say("mushroom", filter ? " + low bit filter" : way == SEARCH ? " with its biome filter" : "", threads, found / t, "hits", c);
}

int main(int n, char **a) {
    if (n != 4) return fprintf(stderr, "usage: bench map-1.6|map-1.12|fine-1.6|fine-1.12|land|continents|mushroom normal|cells|search|filter|vectors THREADS\n"), 2;
    int threads = atoi(a[3]), filter = strcmp(a[2], "normal") != 0;
    if (!strcmp(a[1], "map-1.6")) maps(a[1], MC_1_6_4, L_BIOME_256, -80, -40, 160, 80, threads);
    else if (!strcmp(a[1], "map-1.12")) maps(a[1], MC_1_12_2, L_BIOME_256, -80, -40, 160, 80, threads);
    else if (!strcmp(a[1], "fine-1.6")) maps(a[1], MC_1_6_4, L_RIVER_MIX_4, -80, -40, 160, 80, threads);
    else if (!strcmp(a[1], "fine-1.12")) maps(a[1], MC_1_12_2, L_RIVER_MIX_4, -80, -40, 160, 80, threads);
    else if (!strcmp(a[1], "land")) maps(a[1], MC_1_6_4, L_LAND_256, -80, -48, 160, 96, threads);
    else if (!strcmp(a[1], "continents")) { if (!strcmp(a[2], "cells")) continents_cells(threads); else if (filter) continents_filter(!strcmp(a[2], "vectors"), threads); else continents_normal(threads); }
    else mushroom(!strcmp(a[2], "search") ? SEARCH : filter ? FILTER : NORMAL, threads);
}
