#!/bin/bash
# setup.sh: builds the other tools in ./work on a fresh Ubuntu machine. bench.sh has put Truth.java and bench-bloodseed there.
# The jars come from Mojang and stay in ./work. Never share them. No server is started.
set -euo pipefail
cd "$(dirname "$0")/work"
sudo apt-get update -q; sudo apt-get install -qy openjdk-11-jdk-headless gcc g++ make git curl qtbase5-dev qt5-qmake qttools5-dev-tools >/dev/null
get() { git clone -q "https://github.com/$1"; git -C "$(basename "$1")" checkout -q "$2"; }
get Cubitect/cubiomes e61f90580cbdd883214a8054670dacae655e59c0
get Cubitect/cubiomes-viewer 3acc863
get SeedFinding/mc_biome_java 17af8cb
get SeedFinding/mc_core_java 0edc47a
get SeedFinding/mc_seed_java 55f6242
get SeedFinding/mc_noise_java dbab399
get SeedFinding/mc_math_java 851e9d0
make -C cubiomes native CC=gcc -j >/dev/null
gcc -O3 -march=native -fwrapv -fopenmp -Wall -Wextra -Icubiomes -o bench-cubiomes ../bench.c cubiomes/libcubiomes.a -lm
gcc -o viewer-session ../viewer-session.c
# The same compiler flags as cubiomes gets, on top of the project's own.
(cd cubiomes-viewer && git submodule update -q --init && qmake -qt=5 QMAKE_CXXFLAGS+=-march=native QMAKE_CFLAGS+=-march=native && make -j >/dev/null 2>&1)
curl -sfLo annotations.jar https://repo1.maven.org/maven2/org/jetbrains/annotations/24.1.0/annotations-24.1.0.jar
mkdir -p finder mojang jars
# shellcheck disable=SC2046
javac -nowarn -encoding UTF-8 -cp annotations.jar -d finder $(find mc_*_java/src/main -name '*.java') ../Common.java ../Finder.java 2>/dev/null
javac -d mojang Truth.java ../Common.java ../Bench.java
jar() { curl -sfLo "jars/$1.jar" "https://launcher.mojang.com/v1/objects/$2/server.jar"; echo "$2  jars/$1.jar" | sha1sum -c -; }
jar 1.6.4 050f93c1f3fe9e2052398f7bd6aca10c63d64a87
mkdir -p direct; javac -cp jars/1.6.4.jar -d direct ../Common.java ../Direct.java
jar 1.12.2 886945bfb2b978778c3a0288fd7fab09d315b25f
