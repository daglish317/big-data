#!/usr/bin/env bash
set -euo pipefail
D="${1:-2025-10-15}"; H="${2:-10}"
W=/tmp/analyze; mkdir -p "$W"
hdfs dfs -get -f "/gitpulse/raw/${D}/${D}-${H}.json.gz" "$W/f.gz"
gzip -dc "$W/f.gz" > "$W/h.json"
grep '"type":"WatchEvent"' "$W/h.json" > "$W/w.json"

echo "1. etoiles / dont robots :"
wc -l < "$W/w.json"
grep -c '"login":"[^"]*\[bot\]"' "$W/w.json" || true

echo "2. actions WatchEvent :"
sed 's/.*"action":"\([^"]*\)".*/\1/' "$W/w.json" | sort | uniq -c

echo "3. depots distincts toutes activites :"
awk '{if(match($0,/"name":"[^"]*"/))print substr($0,RSTART+8,RLENGTH-9)}' "$W/h.json" | sort -u | wc -l

echo "4. created_at racine : dans l heure / hors heure :"
sed 's/.*"created_at":"\([^"]*\)".*/\1/' "$W/h.json" | cut -c1-13 > "$W/hr.txt"
HH=$(printf '%02d' "$H")
grep -c "${D}T${HH}" "$W/hr.txt" || true
grep -vc "${D}T${HH}" "$W/hr.txt" || true

rm -f "$W/f.gz" "$W/h.json"