![bloodseed, spelled by nine islands, next to an island in the shape of a drop of blood](docs/header.png)

<p align="center">
  <b>Minecraft's biome generation, rebuilt in <a href="https://blood-lang.org">Blood</a>. Search every seed for anything on the map.</b><br>
  For people and their agents.
</p>

<p align="center">
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-8c1019"></a>
  <img alt="Minecraft Java Beta 1.8 to 1.17" src="https://img.shields.io/badge/Minecraft_Java-Beta_1.8_to_1.17-8c1019">
  <img alt="Linux x86-64" src="https://img.shields.io/badge/platform-Linux_x86--64-8c1019">
</p>

- **The generator**: exact biome maps for Java Beta 1.8 to 1.17, several times faster than cubiomes.
- **The solver**: says which seeds have what you want, without trying them one by one. It can go through all 18 quintillion
  in under 3 minutes on 8 threads.
- **Your own search**: say what must be there and score the rest in a short Blood file. Threads, machines and the list of the
  best are done for you.
- **Ready-made searches**: islands, snow and biomes, or land in the shape of a country, a logo or your name.

Every letter up there is a real island in a real Minecraft world, and so is the drop. bloodseed found them, we only
cropped and coloured them. So are these. [Seeds and places](docs/finds.md).

![Islands in the shape of the United States, Germany, India, France and Poland](docs/countries.png)

<sub>Each from one minute on 100 machines, picked by eye. The outlines are drawn on top.</sub>

## Quickstart

You need Linux on x86-64 and Clang 16 or later (`sudo apt install clang`).

```sh
curl -fsSL https://blood-lang.org/install.sh | sh -s -- --version 0.0.28
export PATH="$HOME/.blood/bin:$PATH"
git clone https://github.com/paukraft/bloodseed && cd bloodseed
BLOOD_CPU=x86-64-v4 blood build -o build/bloodseed   # no AVX-512? Leave BLOOD_CPU out

build/bloodseed find --mushroom 0,0 --land 1,0 --draw found.png
```

## Benchmarks

| | bloodseed | Minecraft's own code | cubiomes |
|---|---:|---:|---:|
| All 2^64 seeds with land in 8 given places, 8 threads | **156 s** | 3,800 years | 181 days, with our fastest filter on top |
| Biome map, 1.6.4 | **21 us** | 270 us (12x) | 168 us (8x) |
| Biome map, 1.12.2 | **34 us** | 622 us (18x) | 350 us (10x) |
| Coast map, 1.6.4 | **6.1 us** | 187 us (30x) | 117 us (19x) |
| Biome map down to 4 blocks, 1.12.2 | **33 us** | not measured | 117 us (3.4x) |
| Seeds with a mushroom island in one place, per second | **62,300** | 35 (1,800x) | 6,130 (10x), with our filter on top |

<sub>In brackets: how many times faster bloodseed is. One thread where nothing else is said. Medians of nine machines with an AMD EPYC. Years and days are extrapolated. Only biomes are
compared: a real new world also gets terrain. Without AVX-512 bloodseed is still 2 to 4 times faster than cubiomes, and goes
through all seeds in 218 s. <a href="bench/README.md">Every number, the method, and how to run it yourself</a>.</sub>

**Exact:** 529 million map cells in 15 versions compared with Mojang's own code. None differ. [Check it](truth/README.md).

## Your own search

One short file. Threads, shards, the best list and the report are done for you.

```blood
namespace bloodseed.examples.mushroom

pub fn search() -> bloodseed.search.Search {
    bloodseed.search.Search {
        version: .V1_3
        wishes: [.Mushroom { x: 0, z: 0 }]
        places: bloodseed.search.around(512, 256)
        first: true
    }
}

pub fn main() -> u8 {
    provide { std.sys.Host, std.tasks.PoolTasks } { bloodseed.search.main(search(), bloodseed.search.Any {}) }
}
```

[examples/](examples) has one with its own score, and `bloodseed guide sdk` explains it. To use bloodseed from another
project, add it to the `deps` of `package.blood` and run `blood pkg lock`:

```blood
Dep { name: "bloodseed", source: .Git { url: "https://github.com/paukraft/bloodseed.git", rev: "COMMIT" }, caps: [.Scheduler, .Stdio, .Env, .Process] }
```

## Ready to use

| Goal | Command |
|---|---|
| Find seeds by what is where | `bloodseed find --mushroom 0,0 --snow 3,1` |
| Find an island in any shape | `bloodseed shape shapes/germany.png --draw germany.png` |
| Find a logo or a face, small enough to see from the air | `bloodseed picture shapes/smiley.png --ink islets --gap 0 --from 16 --to 26 --draw smiley.png` |
| Draw the map of a seed | `bloodseed render -5 -o map.png --layer full:4` |
| Spread a search over many machines | `--shards 32 --shard 0`, or `bloodseed fleet` |
| Learn the rest, in short topics | `bloodseed guide` |

Agents start with [SKILL.md](skills/bloodseed/SKILL.md). Before you search a shape, read [shapes.md](skills/bloodseed/shapes.md).

## Limits

Biomes only: no structures, terrain or spawn point. No 1.18 or later, no large biomes worlds.
[How it works, and all limits](docs/how-it-works.md).

## Contributing

Run `blood test` and `blood run --release bloodseed.prove.main -- verify`. Check changes to the solver against brute force, never against an older solver.

MIT, see [LICENSE](LICENSE) and [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md). Not an official Minecraft product. Not
approved by or associated with Mojang or Microsoft.
