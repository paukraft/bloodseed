#!/bin/bash
# verify.sh: compares bloodseed's maps with the golden files, every version and layer. Needs Blood only.
set -euo pipefail
cd "$(dirname "$0")/.."
blood build bloodseed.golden.main -o build/golden
status=0
for f in truth/golden/*.txt; do v=$(basename "$f" .txt); build/golden "${v%-extra}" "$f" || status=1; done
exit $status
