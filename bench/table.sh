#!/bin/bash
# table.sh [RESULTS]: median, slowest and fastest round per question, tool and number of threads. Says so if two checks of one kind differ.
sort -t$'\t' -k1,3 -k4,4g "${1:-$(dirname "$0")/results.tsv}" | awk -F'\t' '
function out() { if (n) printf "%-11s %-44s %2s threads  median %-12.4g low %-12.4g high %-12.4g %s, %d rounds\n", q, tool, threads, (n % 2 ? v[(n + 1) / 2] : (v[n / 2] + v[n / 2 + 1]) / 2), v[1], v[n], unit, n; n = 0 }
{ if ($1 FS $2 FS $3 != key) { out(); key = $1 FS $2 FS $3; q = $1; tool = $2; threads = $3; unit = $5 } v[++n] = $4
  kind = $6; sub(/:.*/, "", kind); if (index($6, ":") == 0) kind = "map"
  if (($1 FS kind) in check && check[$1 FS kind] != $6) { print "DIFFERENT ANSWERS: " $0; bad = 1; next } check[$1 FS kind] = $6 }
END { out(); if (!bad) print "all answers are equal"; exit bad }'
