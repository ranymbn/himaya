#!/bin/sh
# Compile et lance Himaya sans Maven (JDK 17 ou plus requis).
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac -encoding UTF-8 -sourcepath src/main/java -d out src/main/java/tn/himaya/Main.java
cp -r src/main/resources/* out/
java -cp out tn.himaya.Main "$@"
