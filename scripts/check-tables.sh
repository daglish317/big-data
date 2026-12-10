#!/usr/bin/env bash
# ============================================================================
# Verification des tables et de leur pre-decoupage.
# Attendu : repo_hourly = 12 regions, top_hourly = 1 region.
# Methode : list_regions, commande native du shell HBase (autoritative).
# ============================================================================
set -uo pipefail

hbase shell -n <<'HBASE' 2>&1 | grep -vE "SLF4J|WARN|^$"
puts "=== repo_hourly : attendu 12 regions ==="
list_regions 'repo_hourly'
puts "=== top_hourly : attendu 1 region ==="
list_regions 'top_hourly'
HBASE