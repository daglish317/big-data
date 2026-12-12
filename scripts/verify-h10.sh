#!/usr/bin/env bash
# Recette heure 10. A lancer sur tables VIDES (voir sequence ci-dessous).
set -uo pipefail
hbase shell -n <<'HBASE' 2>&1 | grep -vE "SLF4J|WARN|^$"
puts "=== count repo_hourly (attendu 64648) ==="
count 'repo_hourly', INTERVAL => 100000
puts "=== nanochat (attendu m:s ~ 81) ==="
get 'repo_hourly', 'karpathy/nanochat#1073105947#2025101510'
puts "=== rang 1 (attendu karpathy/nanochat) ==="
get 'top_hourly', '2025101510#01'
HBASE