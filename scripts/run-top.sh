#!/usr/bin/env bash
set -euo pipefail
H="${1:?usage: run-top.sh <yyyyMMddHH>}"
bash /workspace/scripts/build.sh
export HADOOP_CLASSPATH="$(hbase classpath)"
hadoop jar /workspace/build/gitpulse.jar com.gitpulse.jobs.TopJob "/gitpulse/staging/$H" "$H"