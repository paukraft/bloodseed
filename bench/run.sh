#!/bin/bash
# run.sh ROUNDS, on the machine: times every tool once per round, so that a slow moment of the machine hits all of them. Appends to work/results.tsv.
set -uo pipefail
cd "$(dirname "$0")/work" || exit 1
all=$(nproc); mkdir -p logs
game() { (cd logs && java --illegal-access=permit -Xmx2g -cp ../mojang Bench "$1" "../jars/$1.jar" "$2" 2>/dev/null); }
direct() { for _ in $(seq "$1"); do (cd logs && java -Xmx1g -XX:+UseSerialGC -cp ../direct:../jars/1.6.4.jar Direct "$1" 2>/dev/null) & done | awk -F'\t' -v OFS='\t' '{ s += $4; $4 = s; l = $0 } END { print l }'; }
viewer() { # The viewer prints no time, so the whole program is timed. It checks seeds 0 to 2^24 - 1. The seeds below 2^19 are compared.
    ./viewer-session 16777215 "$1" > viewer.session; local start end
    start=$(date +%s%N); QT_QPA_PLATFORM=offscreen ./cubiomes-viewer/cubiomes-viewer --nogui --reset --session=viewer.session --out=viewer.out >/dev/null; end=$(date +%s%N)
    grep -v '^#' viewer.out | awk -v t=$((end - start)) -v n="$1" '{ k++; if ($1 < 524288) { c++; s += $1 } } END { printf "mushroom\tCubiomes Viewer\t%d\t%.6g\thits\tone by one: %d seeds, sum %016x\n", n, k / t * 1e9, c, s }'
}
for _ in $(seq "$1"); do
    game 1.6.4 map-1.6; game 1.12.2 map-1.12; game 1.6.4 land; game 1.6.4 continents; game 1.12.2 mushroom
    for q in map-1.6 map-1.12 land continents mushroom; do java -Xmx2g -cp finder Finder $q; done
    for n in 1 "$all"; do
        for q in map-1.6 map-1.12 fine-1.6 fine-1.12 land continents mushroom; do ./bench-cubiomes $q normal "$n"; ./bench-bloodseed $q "$n"; ./bench-bloodseed-avx2 $q "$n" AVX2; done
        direct "$n"; ./bench-cubiomes continents cells "$n"; ./bench-cubiomes continents filter "$n"; ./bench-cubiomes continents vectors "$n"; ./bench-cubiomes mushroom search "$n"; ./bench-cubiomes mushroom filter "$n"; viewer "$n"
    done 2>> logs/notes
    # All 2^64 seeds at once. Only bloodseed can do this.
    ./bench-bloodseed continents-all "$all"; ./bench-bloodseed-avx2 continents-all "$all" AVX2
done | tee -a results.tsv
