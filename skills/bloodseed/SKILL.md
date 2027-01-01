---
name: bloodseed
description: Make whole Minecraft Java 1.16.5 worlds block by block (terrain, caves, ores, trees, structures) and draw them in 3D, find Java seeds (Beta 1.8 to 1.17) by their biome map or by their blocks, score worlds with own Blood code, or search land in the shape of a country, a logo, a face or Earth. Use when someone wants the blocks of a world without running the game, or a seed with certain continents, snow, mushroom islands, biomes or shapes.
---

# bloodseed

Build once in the repository: `BLOOD_CPU=x86-64-v4 blood build -o build/bloodseed` (AVX-512). On other
CPUs leave `BLOOD_CPU` out. Needs Blood 0.0.28 and Clang 16 or later.

The manual is in the program. Read the topic you need, not all of them:
`bloodseed guide` lists overview, sdk, blocks, draws, pictures, shapes, shards and speed.

## Which way

1. Continents, snow, mushroom islands, or a biome up to 1.6: `bloodseed find`. No code.
2. A preference among many worlds, or a condition that `find` lacks: one Blood file, see
   `bloodseed guide sdk`. Start from `examples/island.blood`.
3. A shape: read [shapes.md](shapes.md) first. A country or another solid outline: `bloodseed shape FILE.png`, a minute is
   enough. A logo or face that fits on the screen in the game:
   `bloodseed picture FILE.png --ink islets`. Earth: `bloodseed earth --anywhere`.
4. A close look: `bloodseed render SEED -o map.png --layer full:4`, with rivers and beaches.
5. Anything made of blocks (caves, ores, villages, terrain) in 1.16.5: `bloodseed guide blocks`, and start from
   `examples/diamonds.blood`.

## Rules

- Say as much as possible in wishes. Each rare draw makes the search faster, each check in your own
  code makes it slower.
- Start with `--seconds 10`, read the report on stderr, then run long. Follow its `hint` line.
- Buffers, `Grid` and `Generator` belong in fields of the judge, never inside `check` or `score`.
- `shape`, `picture --ink islets` and `earth --anywhere` take `--flat 0.5`: they stop when one more minute would bring less
  than half a percent.
- Use `--json` for machines. Seeds are text there. With `find` and your own searches the last line is the report.
- Look at a result before you hand it over: `--draw found.png`, or `bloodseed render SEED -o map.png`.
- Many machines: the same command with `--shards N --shard 0` to `N-1`. `picture` takes only `--shard`.
- On a shared machine set `--threads`.
- Name the Minecraft version with every seed you report. Say what was looked at: biomes only, or
  blocks. The spawn point is never known.

## When nothing is found

- The report says how much of the search was done. Try more `--seconds`, or `--within 4096`.
- Wishes can exclude each other. Drop one at a time to see which.
