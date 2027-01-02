# Benchmark

Six questions, answered by Mojang's own code, by the seed tools we found, and by bloodseed. This folder is not part of
the product.

A to D were measured on 1 January 2027 on nine Boat machines at once, one round each: 8 threads of an AMD EPYC with AVX-512, 16 GB,
Ubuntu 24.04. Every number is the median of the nine, and "times faster" is the median of what each machine saw, with the
lowest and highest in brackets. `results.tsv` has every single number, `machine.txt` the machines. The sources are those of commit 0854bdc.
gcc 13.3 with `-O3 -march=native`, OpenJDK 11.0.33, Blood 0.0.28 with `BLOOD_CPU=x86-64-v4`. "AVX2" is bloodseed built
without that, for CPUs without AVX-512, but measured on the same machines.

Times differ by up to a factor of two between machines, because others share the host. Compare tools within a table.

## A. Biome map of 160 x 80 cells

Cells of 256 blocks:

| tool | 1.6.4, 1 thread | 8 threads | 1.12.2, 1 thread | 8 threads |
|---|---|---|---|---|
| Minecraft's own classes | 270 us | | 622 us | |
| mc_biome (Java) | 16,300 us | | 137,000 us | |
| cubiomes | 168 us | 27.0 us | 350 us | 72.7 us |
| bloodseed, AVX2 | 57.7 us | 12.0 us | 104 us | 23.5 us |
| **bloodseed** | **21.4 us** | **5.3 us** | **33.7 us** | **8.7 us** |
| times faster than cubiomes | 7.8 (6.6 to 8.0) | 6.2 (5.1 to 7.2) | 10.4 (8.6 to 11.0) | 8.4 (6.9 to 9.8) |

Cells of 4 blocks, with hills, rivers and beaches. Here the lead is smaller:

| tool | 1.6.4, 1 thread | 8 threads | 1.12.2, 1 thread | 8 threads |
|---|---|---|---|---|
| cubiomes | 81.4 us | 19.2 us | 117 us | 26.2 us |
| bloodseed, AVX2 | 39.0 us | 11.1 us | 49.2 us | 14.0 us |
| **bloodseed** | **27.4 us** | **7.6 us** | **33.3 us** | **9.4 us** |
| times faster than cubiomes | 2.9 (2.6 to 3.0) | 2.7 (2.2 to 3.3) | 3.4 (2.4 to 3.8) | 2.8 (2.4 to 3.2) |

## B. All seeds with land in 8 given continent cells

Cells of 4096 blocks: (-3,-2) (-3,-1) (-2,1) (1,-2) (2,-2) (3,-2) (1,1) (4,1). About one seed in 10^8 has them all.

| tool | seeds per second, 1 thread | 8 threads | time for all 2^64, 8 threads |
|---|---|---|---|
| Minecraft's own classes, its map of the window | 5.6 million | | 104,000 years with 1 thread, extrapolated |
| Minecraft's own class, wanted cells only | 24.9 million | 154 million | 3,800 years, extrapolated |
| cubiomes, its map of the window | 11.7 million | 30 million | 19,000 years, extrapolated |
| cubiomes, wanted cells only | 104 million | 304 million | 1,900 years, extrapolated |
| mc_biome `BiomeDevice` | 11.4 billion | | 51 years with 1 thread, extrapolated |
| cubiomes + low bit filter | 15.5 billion | 67 billion | 8.7 years, extrapolated |
| cubiomes + low bit filter in vectors | 318 billion | 1.2 trillion | 181 days, extrapolated |
| bloodseed, AVX2 | 2.5 x 10^16 | 9.3 x 10^16 | 218 seconds, measured (98 to 228) |
| **bloodseed** | **3.8 x 10^16** | **1.4 x 10^17** | **156 seconds, measured (72 to 161)** |

The launch film says 149 seconds for this, the median of three earlier runs on one machine, and 7.4 seconds on 28 machines.

Against the fastest filter the full run is 111,000 times faster (86,000 to 130,000). All 18 full runs found the same
183,965,067,060 seeds. By chance alone one expects 183,963,600,529: of 2^25 low parts 130,714 can have all eight cells, and
each of them has the eight cells once in 5^8 seeds.

What the numbers mean:
- The low bit filter is the known trick: whether a draw of 10 is even depends on the low 25 bits of the seed only, so
  255 of 256 low parts are ruled out at once. Seeds ruled out that way count as checked, for every tool.
- Minecraft with "wanted cells only" is called directly, without reflection, in one process for each thread, see `Direct.java`.
  It was measured half an hour after the rest, on nine more machines of the same type.
- The two filters and "wanted cells only" are ours, written in `bench.c` with cubiomes' own functions. The last filter tests
  4096 seeds at a time with AVX-512. We know of no faster one that still tries seeds.
- bloodseed does not try the upper 32 bits of the seed. It solves for them. The seeds are listed in memory and counted.
- bloodseed lists the even seeds. The twin of each, `-7379792620528906219 - seed`, has the same continents and is odd. Both
  are counted. The filters could use the twins too and would then be up to twice as fast.

## C. Coast of 10 x 6 continent cells: 160 x 96 cells of 256 blocks, 1.6.4

Open ocean or not. bloodseed has a way of its own for this and makes one bit per cell, the others make their usual map.
Frozen ocean counts as "not", because the fast way gives it like that.

| tool | 1 thread | 8 threads |
|---|---|---|
| Minecraft's own classes | 187 us | |
| mc_biome (Java) | 12,000 us | |
| cubiomes | 117 us | 25.2 us |
| bloodseed, AVX2 | 25.4 us | 6.1 us |
| **bloodseed** | **6.1 us** | **1.5 us** |
| times faster than cubiomes | 18.6 (10.1 to 19.8) | 16.1 (13.7 to 19.1) |

## D. Seeds with a mushroom island in one given cell of 256 blocks, 1.12.2

Cell (10,-5). Seeds found per second:

| tool | 1 thread | 8 threads |
|---|---|---|
| Minecraft's own classes | 35 | |
| cubiomes, making the cell | 58 | 316 |
| Cubiomes Viewer 4.1.2, search without window | 539 | 1,600 |
| mc_biome `BiomeDevice` | 730 | |
| cubiomes with its own biome filter | 912 | 3,420 |
| cubiomes + low bit filter + its biome filter | 6,130 | 26,800 |
| bloodseed, AVX2 | 21,700 | 96,600 |
| **bloodseed** | **62,300** | **258,000** |
| times faster than the best filter | 10.1 (7.3 to 10.9) | 8.8 (5.8 to 10.3) |

One wanted draw is an easy question: listing its seeds costs almost nothing, and the time goes into checking that there is
sea around the island. So this is a race of map generators.

## E. Whole chunks of 1.16.5

Four worlds, 32 x 32 chunks each, with everything in them: ground, caves, ores, plants, trees and structures. Measured later
than the rest, on one shared machine (AMD EPYC 9375F), one thread, five rounds in turns. Time for one finished chunk:

| round | 1 | 2 | 3 | 4 | 5 | median |
|---|---|---|---|---|---|---|
| Minecraft's own classes | 5.69 ms | 5.38 ms | 4.95 ms | 5.03 ms | 5.04 ms | 5.04 ms |
| bloodseed, AVX2 | 0.141 ms | 0.139 ms | 0.182 ms | 0.143 ms | 0.147 ms | 0.143 ms |
| **bloodseed** | 0.146 ms | 0.148 ms | 0.170 ms | 0.126 ms | 0.121 ms | **0.146 ms** |
| times faster | 39 | 36 | 29 | 40 | 42 | 35 (of the medians) |

With 64 x 64 chunks bloodseed needs 0.122 ms. The game's classes only make the chunks here: no light, no saving, no server. A
real server is slower. Java may use more threads for its memory and compiler, bloodseed has only the one. AVX-512 brings
nothing that can be told apart from the noise here.

Every block is the same: 80 areas at random places in random worlds, 15,273 chunks, one billion blocks, none differs, with and
without AVX-512. Both sides make the chunks in the same order, because in the game trees and ores can depend on it.

    blood build bloodseed.golden_area.main -o build/area && build/area bench 32
    java -Xmx6g -cp truth/classes Area bench JAR MAP 32    # see truth/README.md

## F. Finding Earth

Maps that share 0.48 or more of their land with Earth (the land both have, divided by the land either has). In 1.6.4, 24,576 to
32,768 blocks wide, 8 threads. The best one we ever found, the one in the film, has 0.559.

| | found per second |
|---|---|
| Minecraft's own classes | less than 1 in 13 minutes, estimated |
| **bloodseed** | **at least 400**, measured in three runs of 30 seconds |
| times faster | more than 300,000, estimated. We say "over 100,000" |

Minecraft can only draw one random world after the other, so the question is how rare such a map is. `earth.blood` drew the coasts
of 100,226,473 random seeds, 10 x 6 continent cells each, and tried Earth at 735 places and sizes in every one: 63 reached 0.46, 12
reached 0.47, and none 0.48. So with 95 % certainty it is rarer than 1 in 33 million. Minecraft needs 187 us for such a map (C),
which makes 42,800 a second if 8 threads are 8 times as fast. Comparing the maps with Earth is free for Minecraft here.

bloodseed stopped counting at the best 12,000 of each run, and the worst of these still had 0.489. It was measured on the
machine of E, Minecraft's 187 us on the machines of C. bloodseed looks at the most promising places first and does not promise to
find every good map.

    blood build bloodseed.bench_earth.main -o build/bench-earth && build/bench-earth NUMBER SECONDS    # one thread
    build/bloodseed earth --area --seconds 30 --threads 8 --keep 12000

## Same answers

`blood run --release bloodseed.bench_run.main -- table` stops with "DIFFERENT ANSWERS" if two tools disagree. All agree on:
- A and C: a hash over the first 200 maps, the same seeds for all.
- B: tools that take one seed after the other find the same counts in the first 5 million seeds. Tools with the low bit
  trick, and bloodseed, find the same 701 seeds (count and sum) among the 2^28 seeds behind the first good low part.
- D: the same 297 seeds among the first 2^19, and the same 854 seeds behind the first good low part.

## Where this comparison is not perfect

- Except for "wanted cells only" in B, Minecraft's classes are called through Java reflection. That costs little for maps and
  about half the speed for single continent cells. Neither the game's classes nor mc_biome were tried with more than one thread. A longer warm-up
  made them 12 to 20 % faster in some questions.
- mc_biome keeps 1024 cells per layer, so large maps are made many times over. It is built for single places.
- In D the number of islands depends on the low bits of the seed. bloodseed and the filter take turns over many low parts.
  mc_biome cannot, and starts with one that has about 1.5 times as many as usual.
- Cubiomes Viewer has no condition for continents, so it only takes part in D. Its time includes the start of the
  program and writing the results.
- All machines had the same kind of CPU. We have not measured Intel, older AMD, or a CPU that really lacks AVX-512.

## Other tools, not measured

- SeedcrackerX finds the seed of a world you play in, from its structures. It answers none of these questions.
- GPU tools. We found none that searches the biome layers of 1.0 to 1.17 and publishes a speed. The numbers below are the
  authors' own, for other questions in newer versions, so they do not compare with the tables above:

| tool | game | published speed |
|---|---|---|
| [MountainRangeFinder](https://github.com/Daveofthecave/MountainRangeFinder) | 1.18 to 1.21.4 | up to 20 million seeds per second |
| [JUNO](https://github.com/bryce219/JUNO-Project) | 26.3 | 10.4 billion "stream indexes" per second on an RTX 4080 SUPER |
| [desert-search](https://github.com/xu-shawn/desert-search) | 26.3 | about 9,000 gated seeds per second on 8 rented machines |
| [CUDA-Seed-Finder](https://github.com/tomudding/CUDA-Seed-Finder) | based on cubiomes, 2020 | none |

The idea of solving one draw for the upper half of the seed is older than bloodseed: `MushroomCondition` in mc_biome does
it for a single draw. bloodseed does it for many draws together.

## Repeat it

    blood build bloodseed.bench_run.main -o build/bench-run
    build/bench-run 9

Starts nine large Boat machines ([boat.dev](https://boat.dev), costs money, needs its command line), measures one round on
each, brings back `results.tsv` and `machine.txt`, and deletes the machines. It takes about 20 minutes. `LIBRARY` names other
bloodseed sources than the folder above.

- `bench.c`: cubiomes (kept in C so GCC compiles cubiomes's inline filters fairly). `Bench.java`: Minecraft's classes, found by [`Truth.java`](../truth/Truth.java).
  `Direct.java`: one of them called directly. `Finder.java`:
  mc_biome. `bench.blood`: bloodseed.
- `run.blood` (`bloodseed.bench_run`): builds bloodseed (`build`), sets up and runs the tools on each machine (`setup`, `round`, `machine`, `viewer-session`), drives the machines (`all`), and prints the table of `results.tsv` (`table`).
- Versions: cubiomes e61f905, cubiomes-viewer 3acc863, mc_biome_java 17af8cb, mc_core_java 0edc47a, mc_seed_java 55f6242,
  mc_noise_java dbab399, mc_math_java 851e9d0.

The jars are downloaded from Mojang to the machine and deleted with it. Never share them. No server is started.
