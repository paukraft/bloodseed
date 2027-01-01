#!/bin/bash
# fetch.sh server|client FOLDER VERSION...: downloads official jars from Mojang and checks their SHA-1.
set -euo pipefail
kind=$1; out=$2; shift 2
manifest=$(curl -sSfL https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)
for v in "$@"; do
    url=$(jq -er --arg v "$v" '.versions[] | select(.id == $v) | .url' <<<"$manifest") || { echo "$v is not in the manifest" >&2; exit 1; }
    read -r sha jar < <(curl -sSfL "$url" | jq -er --arg k "$kind" '.downloads[$k] | "\(.sha1) \(.url)"') || { echo "no $kind jar for $v" >&2; exit 1; }
    [ -f "$out/$v.jar" ] || curl -sSfL -o "$out/$v.jar" "$jar"
    echo "$sha  $out/$v.jar" | sha1sum -c -
done
