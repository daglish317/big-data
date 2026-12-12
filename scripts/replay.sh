#!/usr/bin/env bash
# Rejoue la journee fichier par fichier dans l'ordre chronologique et mesure
# le temps de mise a jour du classement (contrainte : < 15 min par fichier).
#   Usage : bash replay.sh [DATE] [H_DEBUT] [H_FIN]
set -uo pipefail

DATE="${1:-2025-10-15}"
H0="${2:-0}"
H1="${3:-23}"
RAW="/gitpulse/raw/${DATE}"
STAGING="/gitpulse/staging"
JAR=/workspace/build/gitpulse.jar
OUT="/workspace/docs/mesures/replay_${DATE}.csv"
LOGS=/tmp/replay-logs
SEUIL=900

mkdir -p "$LOGS" "$(dirname "$OUT")"
bash /workspace/scripts/build.sh > /dev/null          # compilation UNE fois, hors mesure
export HADOOP_CLASSPATH="$(hbase classpath)"
[ -f "$OUT" ] || echo "date;heure;sec_aggregate;sec_top;sec_total;sous_seuil_15min;statut" > "$OUT"

for h in $(seq "$H0" "$H1"); do
  HH="$(printf '%s%02d' "${DATE//-/}" "$h")"
  F="${RAW}/${DATE}-${h}.json.gz"

  if ! hdfs dfs -test -e "$F"; then
    echo "[SKIP] $F absent"; echo "${DATE};${h};0;0;0;-;ABSENT" >> "$OUT"; continue
  fi

  echo ">>> heure ${h} ($HH)"
  t0=$(date +%s)
  if ! hadoop jar "$JAR" com.gitpulse.jobs.AggregateJob "$F" "$STAGING" > "$LOGS/agg_${HH}.log" 2>&1; then
    echo "[FAIL] AggregateJob ${HH} (voir $LOGS/agg_${HH}.log)"
    echo "${DATE};${h};0;0;0;-;ERREUR_AGGREGATE" >> "$OUT"; continue
  fi
  t1=$(date +%s)
  if ! hadoop jar "$JAR" com.gitpulse.jobs.TopJob "${STAGING}/${HH}" "$HH" > "$LOGS/top_${HH}.log" 2>&1; then
    echo "[FAIL] TopJob ${HH} (voir $LOGS/top_${HH}.log)"
    echo "${DATE};${h};$((t1-t0));0;0;-;ERREUR_TOP" >> "$OUT"; continue
  fi
  t2=$(date +%s)

  tot=$((t2-t0)); ok="OUI"; [ "$tot" -ge "$SEUIL" ] && ok="NON"
  echo "${DATE};${h};$((t1-t0));$((t2-t1));${tot};${ok};OK" >> "$OUT"
  grep -E 'EVENTS_READ|BOT_EVENTS|STARS_RAW|STARS_DEDUP|BAD_LINES|ROWS_EMITTED|HOUR_MISMATCH' \
       "$LOGS/agg_${HH}.log" | sed 's/^[[:space:]]*/    /'
  echo "    total ${tot}s (aggregate $((t1-t0))s + top $((t2-t1))s) < 15 min : ${ok}"
done

echo ">>> Mesures : $OUT"