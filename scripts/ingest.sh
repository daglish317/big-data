#!/usr/bin/env bash
# Ingestion GH Archive -> HDFS
#   Usage : bash ingest.sh [DATE] [HEURE_DEBUT] [HEURE_FIN]
#     bash ingest.sh 2025-10-15        -> les 24 heures d une journee
#     bash ingest.sh 2025-10-15 0 3    -> heures 0 a 3 (repartition a 6)
#
# Reprise a deux niveaux :
#   - fichier deja dans HDFS      -> [SKIP]
#   - fichier partiel sur disque  -> curl -C - reprend les octets manquants
set -euo pipefail

DATE="${1:-2025-10-15}"
H_START="${2:-0}"
H_END="${3:-23}"

HDFS_DIR="/gitpulse/raw/${DATE}"
LOCAL_DIR="/workspace/data/${DATE}"
METRICS_DIR="/workspace/docs/mesures"
METRICS="${METRICS_DIR}/ingestion_${DATE}.csv"

mkdir -p "$LOCAL_DIR" "$METRICS_DIR"
hdfs dfs -mkdir -p "$HDFS_DIR"
if [ ! -f "$METRICS" ]; then
  echo "date;heure;taille_octets;sec_download;sec_upload;statut" > "$METRICS"
fi

echo ">>> Ingestion ${DATE}, heures ${H_START} a ${H_END}"

for h in $(seq "$H_START" "$H_END"); do
  # GH Archive : heure SANS zero initial
  FILE="${DATE}-${h}.json.gz"
  URL="https://data.gharchive.org/${FILE}"
  LOCAL="${LOCAL_DIR}/${FILE}"

  if hdfs dfs -test -e "${HDFS_DIR}/${FILE}"; then
    echo "[SKIP] ${FILE} deja dans HDFS"
    continue
  fi

  echo "[GET ] ${FILE}"
  t0=$(date +%s)
  if ! curl -fL --retry 5 --retry-delay 5 --retry-all-errors \
            --connect-timeout 20 --speed-limit 1024 --speed-time 60 \
            -C - -o "$LOCAL" "$URL"; then
    echo "[FAIL] telechargement interrompu : ${FILE} (partiel conserve, relancez le script)"
    echo "${DATE};${h};0;0;0;ERREUR_DOWNLOAD" >> "$METRICS"
    continue
  fi
  t1=$(date +%s)

  # Veracite (5V) : archive tronquee = rejetee, pas ingeree
  if ! gzip -t "$LOCAL" 2>/dev/null; then
    echo "[FAIL] archive corrompue : ${FILE} (supprimee, sera re-telechargee)"
    rm -f "$LOCAL"
    echo "${DATE};${h};0;$((t1-t0));0;ERREUR_GZIP" >> "$METRICS"
    continue
  fi

  SIZE=$(stat -c %s "$LOCAL")
  echo "[PUT ] ${FILE} ($((SIZE/1024/1024)) Mo)"
  hdfs dfs -put -f "$LOCAL" "${HDFS_DIR}/${FILE}"
  t2=$(date +%s)

  echo "${DATE};${h};${SIZE};$((t1-t0));$((t2-t1));OK" >> "$METRICS"
  echo "[ OK ] download $((t1-t0))s / upload $((t2-t1))s"
  rm -f "$LOCAL"
done

echo ">>> Contenu HDFS :"
hdfs dfs -ls "$HDFS_DIR"
echo ">>> Volume total (avant replication) :"
hdfs dfs -du -s -h "$HDFS_DIR"
echo ">>> Mesures : ${METRICS}"