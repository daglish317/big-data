#!/usr/bin/env bash
set -euo pipefail
D="${1:-2025-10-15}"; H="${2:-10}"
W=/tmp/analyze; mkdir -p "$W"
hdfs dfs -get -f "/gitpulse/raw/${D}/${D}-${H}.json.gz" "$W/f.gz"
gzip -dc "$W/f.gz" > "$W/h.json"
grep '"type":"WatchEvent"' "$W/h.json" > "$W/w.json"

echo "M1. noms distincts (bruts / minuscules) puis ids distincts :"
awk '{if(match($0,/"name":"[^"]*"/))print substr($0,RSTART+8,RLENGTH-9)}' "$W/h.json" | sort -u | wc -l
awk '{if(match($0,/"name":"[^"]*"/))print tolower(substr($0,RSTART+8,RLENGTH-9))}' "$W/h.json" | sort -u | wc -l
awk '{if(match($0,/"repo":\{"id":[0-9]+/))print substr($0,RSTART+13,RLENGTH-13)}' "$W/h.json" | sort -u | wc -l

echo "M2. couples acteur/depot etoiles en double :"
awk '{a="";r="";if(match($0,/"login":"[^"]*"/))a=substr($0,RSTART+9,RLENGTH-10);if(match($0,/"name":"[^"]*"/))r=substr($0,RSTART+8,RLENGTH-9);print a"|"r}' "$W/w.json" | sort | uniq -d | wc -l

echo "M3. top 3 depots par nombre d evenements (skew) :"
awk '{if(match($0,/"name":"[^"]*"/))print substr($0,RSTART+8,RLENGTH-9)}' "$W/h.json" | sort | uniq -c | sort -rn | head -3

rm -f "$W/f.gz" "$W/h.json"