# Finds

All of these are places in real worlds. The land is as the game makes it. Only the outline is drawn on top.

## The header

![bloodseed, written in islands](header.png)

Nine islands in nine worlds, set side by side, and a tenth world behind them with the drop. Each letter is about 350
blocks tall. The colours and the outline of the drop are ours. Every cell is the same in the game's own code.

| | Seed | Java | x | z |
|---|---|---|---|---|
| B | `-5323966727532890314` | 1.12.2 | 7892898 | -21439739 |
| L | `-6879518334570761842` | 1.16.5 | -18769046 | -11380673 |
| O | `-262402265217208618` | 1.16.5 | 13599547 | 13322239 |
| O | `7941035921182438976` | 1.16.5 | 2467899 | 9154495 |
| D | `-3757039669733745536` | 1.12.2 | -14866451 | 7430154 |
| S | `-7482134030235583820` | 1.16.5 | -10279832 | -20594886 |
| E | `5715900657022121516` | 1.16.5 | 14383202 | -12590075 |
| E | `-8976090436317388528` | 1.16.5 | 19773416 | -9162822 |
| D | `-1971207115851640958` | 1.12.2 | 15521683 | 978766 |
| drop | `-2055703589405936954` | 1.6.4 | -3025920 | -689664 |

Write your own name: draw a letter as pixel art, one square for each islet, as in `shapes/letters/`. L, O, S and E each took two to
three minutes on 10 to 12 threads. B and D are rarer: 5 minutes on 60 and on 40 machines. All were picked by eye from the best.

```sh
build/bloodseed picture shapes/letters/E.png --ink islets --cells 13 --gap 0 --from 15 --to 17 --seconds 130 --draw E.png
build/bloodseed shape shapes/drop.png --seconds 240 --draw drops.png      # the drop, about 12,600 blocks tall
```

## Countries

![Islands in the shape of the United States, Germany, India, France and Poland](countries.png)

| | Seed (Java 1.6.4) | Middle x | Middle z | Map width |
|---|---|---|---|---|
| United States | `-6135184351744035984` | -3644160 | -16683264 | 28672 |
| Germany | `1159896197474961166` | 11235840 | 21760000 | 35840 |
| India | `4649928842220318880` | -25586432 | 26112768 | 38912 |
| France | `1515489246929467232` | -25645568 | 5462016 | 34816 |
| Poland | `-2890587783098228750` | -8473088 | 23771520 | 36352 |

One minute each on 100 machines with 8 threads, then picked by eye from the best 12 to 15. Every cell of these maps is the
same in the game's own code. Draw one yourself:

```sh
build/bloodseed outline 1159896197474961166 --shape shapes/germany.png --x 11235840 --z 21760000 --width 35840 -o germany.png
```

One machine gets there too, only a little less close: `build/bloodseed shape shapes/germany.png --draw germany.png`.

## A logo

![The logo of boat.dev, and three islands in its shape, in the colours of the logo and as a biome map](boat.png)

| | Seed (Java 1.16.5) | Middle x | Middle z | Width |
|---|---|---|---|---|
| [boat.dev](https://boat.dev) | `-7039075328590441024` | 17068820 | 17742573 | 377 |

Two sails and a hull, small enough to see from the air: `/tp 17068820 200 17742573`. 200 machines with 8 threads found 14.7 million
such seeds in ten minutes, and we picked this one by eye from the best 110. Land and water are the same in cubiomes.

```sh
build/bloodseed render -7039075328590441024 -o boat.png --game 1.16.5 --layer full:4 --x 17068820 --z 17742573 --size 125 --pixels 8
build/bloodseed picture shapes/boat.png --ink islets --cells 16 --from 21 --to 29 --gap 8 --draw boats.png      # find your own
```

## The launch film

The film shows other islands: ten seconds each on 100 machines with 8 threads, picked by eye. Java 1.6.4:

| | Seed | Middle x | Middle z | Map width |
|---|---|---|---|---|
| United States | `8957903970690543260` | -8723712 | -24296960 | 27648 |
| Germany | `-2945972625849919952` | 9371648 | 1034368 | 36352 |
| India | `-7864191238974668292` | -3197952 | -7196416 | 38912 |
| France | `-2914247201544216218` | 2327040 | 26413312 | 37888 |
| Poland | `-8985777001500373284` | 24991744 | -6251520 | 37888 |
| Earth | `6180219256974640790` | -16053248 | 3931648 | 27648 |

Earth took 20 minutes on 500 machines. Every cell of these maps is the same in the game's own
code.
