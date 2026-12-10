#!/usr/bin/env bash
# ============================================================================
# Compilation hors-ligne contre les jars presents dans l'image :
# les versions compilees sont exactement celles executees par le cluster.
# ============================================================================
set -euo pipefail

SRC=/workspace/src/main/java
OUT=/workspace/build
CLASSES="$OUT/classes"
JAR="$OUT/gitpulse.jar"

rm -rf "$CLASSES"
mkdir -p "$CLASSES"

CP="$(find /opt/hadoop/share/hadoop -name '*.jar' | tr '\n' ':')$(find /opt/hbase/lib -name '*.jar' | tr '\n' ':')"

echo ">>> sources"
find "$SRC" -name '*.java' > "$OUT/sources.txt"
wc -l < "$OUT/sources.txt"

echo ">>> compilation"
javac -nowarn -encoding UTF-8 -cp "$CP" -d "$CLASSES" @"$OUT/sources.txt"

echo ">>> packaging"
jar cf "$JAR" -C "$CLASSES" .

echo ">>> OK : $JAR"
jar tf "$JAR" | grep -c '\.class$'