#!/usr/bin/env bash
set -euo pipefail
F="${1:?usage: run-aggregate.sh <fichierHDFS>}"
bash /workspace/scripts/build.sh
export HADOOP_CLASSPATH="$(hbase classpath)"
hadoop jar /workspace/build/gitpulse.jar com.gitpulse.jobs.AggregateJob "$F" /gitpulse/staging