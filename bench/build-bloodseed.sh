#!/bin/bash
# build-bloodseed.sh LIBRARY OUT: builds bench.blood with the library's sources, in a package of its own.
set -euo pipefail
here=$(realpath "$(dirname "$0")"); library=$(realpath "$1"); out=$(realpath -m "$2"); work=$(dirname "$out")/bloodseed-package
rm -rf "$work"; mkdir -p "$work"
for f in "$library"/*.blood; do case $(basename "$f") in main.blood|package.blood|workspace.blood|*_tests.blood) ;; *) cp "$f" "$work";; esac; done
cp "$library/package.lock" "$here/bench.blood" "$work"
echo 'Package { name: "bloodseed", entry: "bench.main", deps: [Dep { name: "image", source: .Blood }] }' > "$work/package.blood"
cd "$work" && BLOOD_CPU=${BLOOD_CPU:-x86-64-v4} blood build -o "$out"
