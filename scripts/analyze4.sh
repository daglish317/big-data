#!/usr/bin/env bash
set -euo pipefail
D="${1:-2025-10-15}"; H="${2:-10}"
W=/tmp/analyze; mkdir -p "$W"
hdfs dfs -get -f "/gitpulse/raw/${D}/${D}-${H}.json.gz" "$W/f.gz"
gzip -dc "$W/f.gz" > "$W/h.json"

awk '{n="";i="";
 if(match($0,/"name":"[^"]*"/))n=tolower(substr($0,RSTART+8,RLENGTH-9));
 if(match($0,/"repo":\{"id":[0-9]+/))i=substr($0,RSTART+13,RLENGTH-13);
 if(n!=""&&i!="")print n"\t"i}' "$W/h.json" | sort -u > "$W/pairs.tsv"

cut -f1 "$W/pairs.tsv" | uniq -d > "$W/dup.txt"
echo "noms portes par plusieurs ids :"
wc -l < "$W/dup.txt"
echo "3 exemples :"
head -3 "$W/dup.txt" | while read -r n; do
  printf '%s -> ' "$n"
  awk -F'\t' -v n="$n" '$1==n{printf "%s ",$2}' "$W/pairs.tsv"
  echo
done
rm -f "$W/f.gz" "$W/h.json"