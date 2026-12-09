#!/usr/bin/env bash
# Création des répertoires HDFS requis par YARN / MapReduce / le projet.
set -euo pipefail

echo ">>> Repertoires systeme"
hdfs dfs -mkdir -p /tmp /user/root /tmp/logs
hdfs dfs -chmod 1777 /tmp /tmp/logs

echo ">>> Repertoires Job History Server"
hdfs dfs -mkdir -p /mr-history/tmp /mr-history/done
hdfs dfs -chmod 1777 /mr-history/tmp /mr-history/done

echo ">>> Repertoires du projet GitPulse"
hdfs dfs -mkdir -p /gitpulse/raw

echo ">>> Etat actuel"
hdfs dfs -ls /