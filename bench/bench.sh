#!/bin/bash
# bench.sh [MACHINES]: the whole benchmark, one round on each of so many Boat machines at once. They are deleted at the end.
# Writes results.tsv and machine.txt here.
# BOAT: how to call the Boat CLI. LIBRARY: the bloodseed sources. TRUTH: the folder with Truth.java.
set -euo pipefail
cd "$(dirname "$0")"
machines=${1:-7}; boat=${BOAT:-boat}; library=${LIBRARY:-..}; truth=${TRUTH:-../truth}
label=bloodseed-bench=run-$$-$(date +%s); work=$(mktemp -d)
end() { $boat delete --label "$label" --yes --json >/dev/null; echo "machines left: $($boat list --label "$label" --json | grep -o 'bx_[a-z0-9]*' | sort -u | wc -l)"; rm -rf "$work"; }
trap end EXIT; trap 'exit 130' INT TERM HUP
mkdir -p "$work/up/work"
./build-bloodseed.sh "$library" "$work/up/work/bench-bloodseed"
BLOOD_CPU=x86-64-v3 ./build-bloodseed.sh "$library" "$work/up/work/bench-bloodseed-avx2"
rm -rf "$work/up/work/bloodseed-package"
sources=$(cat $(find "$library/src" -name '*.blood' | LC_ALL=C sort) bench.* ./*.java | sha256sum | cut -c1-16)
cp ./*.java ./*.c setup.sh run.sh "$work/up"; cp "$truth/Truth.java" "$work/up/work"
tar czf "$work/up.tgz" -C "$work/up" .
one() { # NUMBER: one machine, from start to results
    local id
    id=$($boat new --json --no-env --no-snapshots --type large --ttl 7200 --name "bloodseed-bench-$1" --label "$label" | grep -o 'bx_[a-z0-9]*' | head -1)
    on() { $boat exec "$id" --timeout 0 -- bash -c "$1" >&2; }
    $boat files put "$id" "$work/up.tgz" /home/user/up.tgz >/dev/null
    on 'mkdir bench && tar xzf up.tgz -C bench && bench/setup.sh > setup.log 2>&1 || { tail setup.log; exit 1; }'
    on '{ lscpu | grep -E "^(Model|Model name|CPU\(s\)|L3 cache):"; uname -sr; gcc --version | head -1; java -version 2>&1 | head -1; } > bench/work/machine.txt'
    on "sleep 20; bench/run.sh 1 > run.log"
    for f in results.tsv machine.txt; do $boat files get "$id" /home/user/bench/work/$f "$work/$1.$f" >/dev/null; done
}
runs=()
for n in $(seq "$machines"); do one "$n" > "$work/$n.log" 2>&1 & runs+=($!); done
failed=0; for p in "${runs[@]}"; do wait "$p" || failed=$((failed + 1)); done
[ "$failed" = 0 ] || { echo "$failed of $machines machines failed"; tail -n 5 "$work"/*.log; }
cat "$work"/*.results.tsv > results.tsv
{
    echo "$((machines - failed)) Boat machines of type large, one round each, $(date -u +"%d %B %Y, %H:%M UTC")"
    echo "bloodseed and benchmark sources: sha256 $sources"
    cat "$work"/*.machine.txt | sort | uniq -c | sort -rn
} > machine.txt
cat machine.txt; ./table.sh results.tsv
