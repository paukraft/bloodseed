# Ground truth from the real game

Golden biome layers, computed by Mojang's own classes. `Truth.java` loads an official jar, finds the
layer classes by their shape, calls the game's factory for a plain default world, walks from the last
layer up to the continents and calls each layer. It reimplements no layer. The salt of every layer is
checked against the seed state the game stored, so a wrong name stops the program.

## Check bloodseed

    blood run --release bloodseed.prove.main -- verify

Compares bloodseed with every case here: 15 versions, 180,180 maps, 529 million cells, in a few seconds. Needs Blood only. The cases of `voronoi:1` are
skipped, because bloodseed stops at cells of 4 blocks. Versions with the same rules have the same
maps. Beta 1.8.1 and 1.17.1 have no golden file here. We compared them once with the game's classes,
1,500 maps of `full:4` and 120 of every other layer each: none differ.

## Rebuild

    blood run --release bloodseed.prove.main -- generate PATH_TO_CUBIOMES [VERSION...]

It downloads the jars from Mojang's version manifest (SHA-1 checked in Blood) into `jars/`, writes
`golden/`, then builds `check` from `check.blood` against `libcubiomes.a` (cubiomes on the same
cases) and keeps its report in `logs/VERSION.check`. The exit code is 1 if any case differs. Needs
Blood, JDK 11, curl and a built `libcubiomes.a`. The case list comes from a fixed random seed, so a
rebuild gives the same files.

To download official jars alone (SHA-1 checked):

    blood run --release bloodseed.prove.main -- fetch server|client FOLDER VERSION...

## Whole worlds

`terrain-`, `features-` and `structures-1.16.5.txt` were made by the game's own code: ground after each step, every tree, ore and
plant alone, and structures with all their pieces. `verify` checks them too. Without the jar it leaves out the structures that
follow Mojang's plans.

To build more and check 1.16.5 world generation (terrain, features, structures and full areas) against
Mojang's classes (`Terrain.java`, `Features.java`, `Structures.java`, `Area.java`):

    blood run --release bloodseed.prove.main -- worldgen [terrain|features|structures|area...]

Never ship or share `jars/`. Mojang does not list a server jar for 1.0 and 1.1, so those two use the
official client jar. Everything else uses the server jar.

Other commands, run inside `logs/` because the game writes a log folder where it runs:

    java -cp ../classes Truth chain VERSION ../jars/VERSION.jar
    java -cp ../classes Truth dump  VERSION ../jars/VERSION.jar SEED LAYER X Z W H
    java -cp ../classes Truth twin  VERSION ../jars/VERSION.jar SEEDS

`dump` prints the values of a region, for finding the cell behind a wrong hash. `twin` compares seed S
with -7379792620528906219 - S.

## File format

`golden/VERSION.txt` has the layers from the continents to `zoom:64`. `golden/VERSION-extra.txt` has
the layers after that, down to blocks. Both are ASCII with one case per line, `\n` line ends, single
spaces, no header, no comments and no trailing space:

    SEED LAYER X Z W H raw V V V ...
    SEED LAYER X Z W H fnv HASH

- `SEED`: world seed, signed 64-bit decimal.
- `LAYER`: name from the lists below.
- `X Z`: first cell, signed decimal, in cells of that layer (not blocks). `W H`: size in x and z.
- `raw`: used when W * H <= 64. Exactly W * H decimal values, row by row: `(X,Z) (X+1,Z) ...`.
- `fnv`: used for larger regions. FNV-1a 64 as 16 lower case hex digits, over the same values in the
  same order, each as two bytes, low byte first. Start 0xcbf29ce484222325, prime 0x100000001b3; for
  each byte: xor, then multiply.

Longest line: under 300 bytes. All values fit in 16 bits. From 1.7 on, `special:1024` and the layers
after it up to `deepocean:256` can carry a variant in bits 8 to 11.

Each layer has 420 cases. The first 40 rounds use 20 special seeds (0, 1, -1, the smallest and largest
number, the twin of 0, single high bits and more), the rest random seeds of which about half have the
top bit set. Regions cycle through: small ones at the origin, small ones anywhere up to the world
border at 30 million blocks, odd offsets, 40x33 around the origin, single cells, 160x80 around the
origin, and up to 128x78 anywhere.

## Layers

The number is the width of a cell in blocks. `continent` has cells of 4096 blocks.

1.0 to 1.6: continent, zoom:2048, land:2048, zoom:1024, land:1024, snow:1024, zoom:512, land:512,
zoom:256, land:256, mushroom:256, biome:256, zoom:128, zoom:64.

1.7 and later: continent, zoom:2048, land:2048, zoom:1024, land:1024, land:1024b, land:1024c,
island:1024, snow:1024, land:1024d, cool:1024, heat:1024, special:1024, zoom:512, zoom:256, land:256,
mushroom:256, deepocean:256, biome:256, bamboo:256 (1.14 and later), zoom:128, zoom:64.

Extra files:

- 1.0: zoom:32, land:32, shore:32, zoom:16, zoom:8, zoom:4, smooth:4, rivermix:4, voronoi:1
- 1.1 to 1.6: hills:64, zoom:32, land:32, zoom:16, shore:16, swampriver:16, zoom:8, zoom:4, smooth:4,
  rivermix:4, voronoi:1
- 1.7 and later: edge:64, hills:64, sunflower:64, zoom:32, land:32, zoom:16, shore:16, zoom:8, zoom:4,
  smooth:4, rivermix:4, oceanmix:4 (1.13 and later), voronoi:1 (up to 1.14)

## One quirk of the game

From 1.7 to 1.12 the last layer, `voronoi:1`, asks its parent for `(w >> 2) + 2` columns (1.6 asks for
`+ 3`). For some sizes that are not a multiple of 4 this is too few, and the game returns old buffer
contents. The game itself only reads 1x1 and 16x16 there, so players never see it. The golden cases
for `voronoi:1` therefore use a size of 1 or a multiple of 4.
