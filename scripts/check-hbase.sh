#!/usr/bin/env bash
# Validation HBase : jars, etat du Master, puis test fonctionnel.
set -uo pipefail

echo "=== A. Jars Hadoop embarques (doivent etre en 3.x) ==="
ls /opt/hbase/lib | grep -E '^hadoop-(common|hdfs-client)-' || true

echo
echo "=== B. Etat du Master (JMX) ==="
curl -sS "http://hbase-master:16010/jmx?qry=Hadoop:service=HBase,name=Master,sub=Server" \
  | grep -oE '"(numRegionServers|numDeadRegionServers|averageLoad)"[[:space:]]*:[[:space:]]*[0-9.]+' \
  || echo "(bean indisponible - master pas encore actif)"

echo
echo "=== C. TEST FONCTIONNEL : ecrire, lire, supprimer ==="
cat > /tmp/smoke.rb <<'RUBY'
create 'smoke', 'cf'
put 'smoke', 'r1', 'cf:q', 'ok'
get 'smoke', 'r1'
disable 'smoke'
drop 'smoke'
exit
RUBY
hbase shell -n /tmp/smoke.rb 2>&1 | grep -v SLF4J | tail -30