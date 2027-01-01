#!/bin/bash
# Rebuilds the golden files from Mojang's jars and checks cubiomes against them.
#   ./generate.sh PATH_TO_CUBIOMES [VERSION...]
set -euo pipefail
cd "$(dirname "$0")"
cubiomes=$(realpath "$1"); shift
versions=${*:-1.0 1.1 1.2.5 1.3.2 1.4.7 1.5.2 1.6.4 1.7.10 1.8.9 1.10.2 1.12.2 1.13.2 1.14.4 1.15.2 1.16.5}
mkdir -p jars classes golden logs
javac -d classes Truth.java
gcc -O2 -Wall -fwrapv -I"$cubiomes" -o check check.c "$cubiomes/libcubiomes.a" -lm
status=0
for v in $versions; do
    # The manifest has no server jar before 1.2.5. The client jar holds the same classes.
    kind=server; case $v in 1.0|1.1) kind=client;; esac
    ./fetch.sh $kind jars "$v"
    # The game writes a log folder, so it runs in logs/.
    (cd logs && java --illegal-access=permit -Xmx2g -XX:ActiveProcessorCount=2 -cp ../classes Truth golden "$v" "../jars/$v.jar" "../golden/$v.txt" "../golden/$v-extra.txt" > "$v.out" 2> "$v.err") \
        || { tail -5 "logs/$v.err"; exit 1; }
    ./check "$v" "golden/$v.txt" "golden/$v-extra.txt" > "logs/$v.check" || status=1
    tail -1 "logs/$v.check"
done
exit $status
