#!/usr/bin/env bash
set -euo pipefail
bash /workspace/scripts/build.sh
echo ">>> verification du schema contre le cluster reel"
HBASE_CLASSPATH=/workspace/build/gitpulse.jar hbase com.gitpulse.tools.CheckSchema