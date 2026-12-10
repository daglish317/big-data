#!/usr/bin/env bash
# Usage : fetch-and-extract.sh <chemin-sur-le-miroir-apache> <nom-du-fichier> <dossier-destination>
# 1) utilise vendor/<fichier> s'il existe (mode hors-ligne)
# 2) sinon le cache BuildKit (/dl) s'il contient deja une archive valide
# 3) sinon telecharge avec reprise (curl -C -) en essayant plusieurs miroirs
set -euo pipefail

PATH_ON_MIRROR="$1"; FILE="$2"; DEST="$3"
MIRRORS="${APACHE_MIRRORS:-https://dlcdn.apache.org https://downloads.apache.org https://archive.apache.org/dist}"
CACHE=/dl
OUT="$CACHE/$FILE"
mkdir -p "$CACHE" "$DEST"

valid() { [ -s "$1" ] && gzip -t "$1" 2>/dev/null; }

if valid "/vendor/$FILE"; then
  echo "[LOCAL] $FILE trouve dans vendor/"
  OUT="/vendor/$FILE"
elif valid "$OUT"; then
  echo "[CACHE] $FILE deja telecharge"
else
  rm -f "$OUT"
  ok=0
  for round in 1 2 3 4 5; do
    for m in $MIRRORS; do
      url="$m/$PATH_ON_MIRROR"
      echo "[GET ] $url (passe $round/5)"
      curl -fL --connect-timeout 20 --speed-limit 1024 --speed-time 60 \
           --retry 5 --retry-delay 5 --retry-all-errors \
           -C - -o "$OUT.part" "$url" || true
      if valid "$OUT.part"; then mv "$OUT.part" "$OUT"; ok=1; break 2; fi
    done
    echo "[WARN] echec, nouvelle passe dans 10 s (le telechargement partiel est conserve)"
    sleep 10
  done
  if [ "$ok" -ne 1 ]; then
    echo "[ERREUR] impossible de telecharger $FILE." >&2
    echo "         Relancez 'docker compose build' (reprise automatique) ou deposez" >&2
    echo "         l'archive dans vendor/ (voir README)." >&2
    exit 1
  fi
fi

echo "[TAR ] extraction de $FILE -> $DEST"
tar -xzf "$OUT" -C "$DEST" --strip-components=1