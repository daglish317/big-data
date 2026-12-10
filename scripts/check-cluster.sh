#!/usr/bin/env bash
# Diagnostic de la plateforme GitPulse. A lancer depuis le conteneur client.
# Pas de "set -e" : un test en echec ne doit pas empecher les suivants.
set -uo pipefail

echo "=== 1. VERSIONS ==="
hdfs version | head -1
hbase version 2>/dev/null | head -1
echo "Jars Hadoop dans HBase :"; ls /opt/hbase/lib | grep -E '^hadoop-(common|hdfs-client)-' || true

echo
echo "=== 2. HDFS ==="
hdfs dfsadmin -report | grep -E "Live datanodes|Under replicated blocks|Missing blocks:"

echo
echo "=== 3. YARN ==="
yarn node -list 2>/dev/null | grep -E "Total Nodes|RUNNING"

echo
echo "=== 4. HBASE via JMX (sans jq : absent de l'image) ==="
curl -sS "http://hbase-master:16010/jmx?qry=Hadoop:service=HBase,name=Master,sub=Server" \
  | grep -oE '"(numRegionServers|numDeadRegionServers|averageLoad)"[[:space:]]*:[[:space:]]*[0-9.]+' \
  || echo "(valeurs absentes : le Master n'est PAS actif -> docker compose logs hbase-master)"

echo
echo "=== 5. HBASE via shell ==="
printf 'status\nexit\n' > /tmp/status.rb
hbase shell -n /tmp/status.rb 2>&1 | grep -E "active master|servers|dead|ERROR"

echo
echo "=== 6. FICHIERS INGERES ==="
hdfs dfs -ls /gitpulse/raw 2>/dev/null || echo "(aucun fichier ingere pour l'instant)"