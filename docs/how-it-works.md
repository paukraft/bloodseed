# How it works

Minecraft up to 1.17 builds its biome map in layers. The first says where continents start, later ones
add snow, islands and biomes. Every decision is a draw: a random number from the seed and the cell,
and its remainder by a small number. "One in ten is land" is a remainder of zero by ten.

These random numbers use only plus and times. Fix the lower half of the seed, and every draw depends
on the upper half along a straight line. So "all these draws come out right" asks for the points of a
regular grid inside a box, and those can be listed directly. The seeds in between are never touched.

What a draw cannot say, such as the open water around a mushroom island, is then checked on the exact
map. Your own checks and score come last and see only seeds that have all wishes.

The report after each search shows how much time each step took, and says so when your own code is
what holds it back.

## Blocks

For 1.16.5 bloodseed also makes the world itself, in the same steps as the game: noise, grass and sand, caves, then structures,
ores, trees and plants. Each step is only as exact as it has to be: where the noise can only be stone or only be air, it is not
calculated. Every thing that is placed has random numbers of its own, so you can have the ores without the trees.

- Villages, outposts, mansions, igloos, ships, ruins, portals and fossils follow plans that belong to Mojang. bloodseed
  reads them from your own jar of the game. Without it they are left out, and the ground is not levelled for villages.
- Trees of neighbouring chunks meet, so a few blocks depend on which chunk the game makes first, and that depends on where
  the player goes. bloodseed has a fixed order, and compares with a game that keeps the same order.
- What happens later is not made: water does not flow, gravel does not fall, grass does not grow.
- No mobs, no contents of chests.

## Limits

- No 1.18 or later. Those versions place biomes with noise.
- Searches look at biomes, down to cells of 4 blocks (`full:4`): with hills, beaches, rivers and the kinds of ocean. Blocks
  exist for 1.16.5 and the Overworld only. No spawn point, no large biomes worlds.
- From 1.7 on a single biome cannot be wished for, because the climate decides which draw counts.
  Check it on the map in your own code. Land, ocean, snow and mushroom islands work.
- From 1.7 on snow also grows over water from a neighbour. A wish for snow misses such seeds: about a quarter of those
  with snow at a cell next to the origin, 40 to 44 % further out, and most of them if you wish for several snow cells
  together. All other wishes miss nothing.
- Every biome map belongs to two seeds. Searches print the even one, `bloodseed twin` tells the other. Terrain and
  structures differ between the two. From 1.13 on they share all land and coasts, but not which oceans are warm or cold.
- Loose wishes match more seeds than anyone can list. A search is then a sample, and the report says
  how much of the whole it covered.

## Inside

| Folder | What is in it |
|---|---|
| `src/core` | the library: `search` (threads, shards, checks, score, report), `wish`, `solve` (all seeds with wanted draws), exact maps (`gen`, `version`, `rng`, and `fine`, `sea` from 1:64 down to 1:4), `land` (fast coasts for 1.0 to 1.6), `render` (PNG) |
| `src/terrain` | the ground of 1.16.5 block by block: noise, surface, caves, ores, trees, plants, and the 3D pictures (`view`) |
| `src/structures` | where structures start, all their pieces and blocks, and whole areas with everything (`area`) |
| `src/shapes` | land in the shape of an outline or of Earth: the target (`figure`, `earth`), the search (`earthsearch`, `hope`, `flat`), how much it looks like it (`score`, `parts`), maps under the outline (`outline`) |
| `src/pictures` | small pictures from deserts, mushroom islands and islets: `hunt` starts them, `fit` and `islet` are for logos and faces |
| `cli` | the command line and its guide |
| `examples` | programs to copy |
| `shapes` | pictures to start from |
| `skills` | what agents should read |
| `truth` | maps made by Mojang's own code, and the check against them |
| `bench` | the benchmark |
