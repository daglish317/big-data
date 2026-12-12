#!/usr/bin/env bash
set -euo pipefail
bash /workspace/scripts/build.sh
HBASE_CLASSPATH=/workspace/build/gitpulse.jar hbase com.gitpulse.client.QueryClient "$@"