# Shapes: countries, logos, faces, Earth

What we learned by finding a smiley, a boat, five countries and Earth. Read it before you search a shape.

## Pick the way by size

| | `shape FILE` | `picture FILE --ink islets` |
|---|---|---|
| for | countries, one solid figure | logos and faces, several separate pieces |
| versions | 1.0 to 1.6 | 1.7 to 1.17 |
| width | 7,000 to 30,000 blocks, seen on a map only | 250 to 450 blocks, seen from the air |
| finest part | about 1,500 blocks | one cell of 64 blocks |
| one minute, 8 threads | a good result | thousands of hits, the best ones good |

- Pieces that have to stay apart need `islets`. In `shape` a gap narrower than about 2,500 blocks grows shut.
- `earth` is its own command. Its best maps are near the limit of the game: about 0.56 of 1, and we estimate
  0.60 as the best that exists. More machines do not change what people see.

## Draw the picture for the game

`shape`: any outline in black and white, such as `shapes/germany.png`. Leave out far islands that are small.

`islets`: give it the logo as it is, black on white. It picks the cells by itself, for every place anew. Letters are
pixel art in `shapes/letters/`, one square for each cell.

- `--gap` widens the thin gaps, in pixels of the picture on each side. Between pieces a tenth of the width is good,
  less grows together.
- `--cells` is the most land it may use. Up to 12 cells nearly any pattern has a seed, every cell more is about nine
  times rarer. The search weighs that by itself, so 16 is fine for long runs.
- `--from 21 --to 29` is 340 to 460 blocks. Larger pictures need more cells.

    bloodseed picture shapes/smiley.png --ink islets --from 16 --to 26 --gap 0 --draw found.png
    bloodseed picture shapes/boat.png --ink islets --cells 16 --from 21 --to 29 --gap 8 --draw found.png

Why it works: the low 26 bits of a seed and the place decide how every cell grows into a coast, before any land is there.
Trying a coast takes a microsecond, solving for the upper bits a thousand times as long. So `src/pictures/fit.blood` looks at about a
million coasts a second and thread, changes the cells until each follows the picture, and only the best are solved. An earlier
version had one fixed pattern and took any coast. Its boats were blobs, and 100 machines found 156 in ten minutes. Now
one machine with 8 threads finds about a hundred a second.

## How long

More time helps less and less. Five countries with an earlier version of the score, share of what 19 machine hours reach:
1 minute 73 to 93 %, on average 88 %, 15 minutes 93 %, 1 hour 95 %, 3 hours 97 %. `--flat 0.5`
stops when one more minute would bring less than half a percent. Start with a minute and look. If the picture is wrong,
change the picture or the score, not the number of machines.

## A score is not a look

People do not see overlap. They see, in this order: how many pieces there are, holes, land that sticks out, missing tips.
The score therefore counts
- a large hole far more than the same land missing along the coast (`Figure.hole`),
- land outside twice as much as land missing inside (`Figure.outside`),
- narrow parts such as Florida up to 2.8 times (`Figure.care`),
- land that goes on outside, so that the figure is no island: a fifth of its size more takes off a good third (`Parts.alone`),
- land in a gap between pieces eight times, and pieces grown together halve the rank.

For `islets` every piece counts the same as a whole, whatever its size. By area alone the small sail of the boat shrank to
a dot. Pointed tips count up to 1.7 times, and the least complete piece pulls the rank down.

When somebody says a result is bad, ask what they see, or let them circle it. Then put that into the score and search
again. Look at the best twelve yourself every time, `--draw` makes the sheet.

Compare two maps only in the same style: same colours, same line width. A thick coastline on a dark sea flatters any map.
To compare with a map you only have as a picture, measure your own from a picture with the same lines on top.

## Be able to prove it

- Give seed, version and coordinates. `bloodseed outline SEED --shape FILE --x X --z Z --width W -o a.png` draws it again.
- Check what you publish with a second program, such as cubiomes: all cells of land and sea have to agree.
- The outline is drawn on top, the land is not touched. Say so. Never fill up a picture with plain sea: show more map.
- Say how it was found: time, threads, machines, and whether you picked it by eye or took the first line.
- For a speed claim use a `--shard` that nobody has searched, and count how many of ten runs get there.
- "Covered" seeds are mostly ruled out in groups. Drawn coasts are the honest large number.
- Biome maps do not show hills, rivers on old maps, or trees. For small shapes let the game's server make the place once.

## Many machines

`bloodseed fleet --machines 20 -- shape shapes/france.png --seconds 600`. It starts at most about 90 machines a minute, because
Boat charges for more. Machines show as idle while they search, since the command runs without a terminal. All are
deleted at the end. Short runs on few machines are usually enough, see above.

## Making a search better

1. Count good maps per minute, not the best one. The best is luck.
2. Let every machine run every setting, in a different order. Machines differ more than settings.
3. Use many short rounds with new places (`ROUND`). Staying with the first places finds fewer of the very best.
4. See what each step throws away. The last steps cost 1 % of the time, so let more through to them.
5. Limit the memory (`ulimit -v`) when you try new shapes.
