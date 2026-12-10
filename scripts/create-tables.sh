#!/usr/bin/env bash
# Creation des tables HBase. Idempotent : relancer est sans danger.
set -uo pipefail

echo ">>> creation / verification des tables"

hbase shell -n <<'HBASE' 2>&1 | grep -vE "SLF4J|WARN|ERROR.*ZooKeeper" || true
unless list.include?('repo_hourly')
  create 'repo_hourly',
    {NAME => 'm', VERSIONS => 1},
    SPLITS => ['3','6','9','c','f','i','l','o','r','u','x']
  puts 'repo_hourly : creee (12 regions)'
else
  puts 'repo_hourly : deja presente'
end

unless list.include?('top_hourly')
  create 'top_hourly', {NAME => 't', VERSIONS => 1}
  puts 'top_hourly : creee'
else
  puts 'top_hourly : deja presente'
end
HBASE

echo ">>> descripteurs resultants"
hbase shell -n <<'HBASE' 2>&1 | grep -E "TABLE|=>|SPLITS|FAMILIES|=> 'm'|=> 't'" || true
describe 'repo_hourly'
describe 'top_hourly'
HBASE