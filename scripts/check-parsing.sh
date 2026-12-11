#!/usr/bin/env bash
# M2 : valide GhEvent sur N lignes REELLES d'un fichier horaire deja dans HDFS.
# Usage (dans le conteneur client) : bash scripts/check-parsing.sh [DATE] [HEURE] [N]
set -euo pipefail
D="${1:-2025-10-15}"; H="${2:-10}"; N="${3:-100}"
W=/tmp/check; mkdir -p "$W"
bash /workspace/scripts/build.sh
hdfs dfs -get -f "/gitpulse/raw/${D}/${D}-${H}.json.gz" "$W/f.json.gz"
HBASE_CLASSPATH=/workspace/build/gitpulse.jar hbase com.gitpulse.tools.CheckParsing "$W/f.json.gz" "$N"
rm -f "$W/f.json.gz"
