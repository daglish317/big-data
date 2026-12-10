#!/usr/bin/env bash
# Analyse 5V d un fichier horaire GH Archive (etape 2 du sujet).
# Usage : bash analyze.sh [DATE] [HEURE]
set -euo pipefail

DATE="${1:-2025-10-15}"
H="${2:-10}"
FILE="${DATE}-${H}.json.gz"
WORK=/tmp/analyze
mkdir -p "$WORK"

echo ">>> Recuperation de ${FILE} depuis HDFS"
hdfs dfs -get -f "/gitpulse/raw/${DATE}/${FILE}" "$WORK/$FILE"
gzip -dc "$WORK/$FILE" > "$WORK/h.json"

TOTAL=$(wc -l < "$WORK/h.json")

echo
echo "=== VOLUME ==="
echo "compresse   : $(stat -c %s "$WORK/$FILE") octets"
echo "decompresse : $(stat -c %s "$WORK/h.json") octets"
echo "evenements  : $TOTAL"

echo
echo "=== VARIETE : types d evenements ==="
awk '{ if (match($0, /"type":"[^"]*"/)) print substr($0, RSTART+8, RLENGTH-9) }' "$WORK/h.json" \
  | sort | uniq -c | sort -rn

echo
echo "=== VERACITE : comptes robots ==="
awk '{ if (match($0, /"login":"[^"]*"/)) print substr($0, RSTART+9, RLENGTH-10) }' "$WORK/h.json" > "$WORK/actors.txt"
BOTS=$(grep -c '\[bot\]' "$WORK/actors.txt" || true)
echo "acteurs [bot] : $BOTS / $TOTAL"

echo
echo "=== VERACITE : doublons d identifiant d evenement ==="
awk '{ if (match($0, /"id":"[^"]*"/)) print substr($0, RSTART+6, RLENGTH-7) }' "$WORK/h.json" > "$WORK/ids.txt"
UNIQ=$(sort -u "$WORK/ids.txt" | wc -l)
echo "ids uniques : $UNIQ / $TOTAL  -> doublons : $((TOTAL - UNIQ))"

echo
echo "=== VERACITE : lignes sans champ obligatoire ==="
echo "sans type       : $(grep -vc '"type":"' "$WORK/h.json" || true)"
echo "sans created_at : $(grep -vc '"created_at":"' "$WORK/h.json" || true)"
echo "sans repo.name  : $(grep -vc '"name":"' "$WORK/h.json" || true)"

echo
echo "=== VALEUR : les etoiles (WatchEvent) ==="
grep -m1 '"type":"WatchEvent"' "$WORK/h.json" > "$WORK/sample.json" || true
head -c 900 "$WORK/sample.json"; echo
echo "WatchEvent       : $(grep -c '"type":"WatchEvent"' "$WORK/h.json" || true)"

grep '"type":"WatchEvent"' "$WORK/h.json" \
  | awk '{ if (match($0, /"name":"[^"]*"/)) print substr($0, RSTART+8, RLENGTH-9) }' \
  > "$WORK/starred.txt"
echo "depots distincts : $(sort -u "$WORK/starred.txt" | wc -l)"
echo "top 5 de l heure :"
sort "$WORK/starred.txt" | uniq -c | sort -rn | head -5

rm -f "$WORK/$FILE" "$WORK/h.json"