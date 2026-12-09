# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jdk

# --- Versions figées : les 6 membres auront exactement les mêmes binaires ---
ENV HADOOP_VERSION=3.4.3 \
    HBASE_VERSION=2.6.7 \
    JAVA_HOME=/opt/java/openjdk \
    HADOOP_HOME=/opt/hadoop \
    HBASE_HOME=/opt/hbase \
    HADOOP_CONF_DIR=/opt/hadoop/etc/hadoop \
    HBASE_CONF_DIR=/opt/hbase/conf
ENV HADOOP_COMMON_HOME=$HADOOP_HOME \
    HADOOP_HDFS_HOME=$HADOOP_HOME \
    HADOOP_YARN_HOME=$HADOOP_HOME \
    HADOOP_MAPRED_HOME=$HADOOP_HOME
ENV PATH=$HADOOP_HOME/bin:$HADOOP_HOME/sbin:$HBASE_HOME/bin:$PATH

# --- curl : téléchargement + healthchecks | wget : ingestion | jq : analyse JSON ---
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl wget jq ca-certificates \
 && rm -rf /var/lib/apt/lists/*

# --- Hadoop ---
RUN --mount=type=cache,target=/downloads \
    set -eu; \
    URL="https://archive.apache.org/dist/hadoop/common/hadoop-${HADOOP_VERSION}/hadoop-${HADOOP_VERSION}.tar.gz"; \
    echo ">>> Telechargement Hadoop ${HADOOP_VERSION}"; \
    curl -fL --retry 5 --retry-delay 5 --retry-all-errors -C - -o /downloads/hadoop.tar.gz "$URL"; \
    EXP=$(curl -fsL --retry 3 "$URL.sha512" | grep -oE '[0-9a-fA-F]{128}' | head -n1 || true); \
    if [ -n "$EXP" ]; then \
      [ "$EXP" = "$(sha512sum /downloads/hadoop.tar.gz | cut -d' ' -f1)" ] \
        || { echo "ERREUR: integrite Hadoop invalide"; exit 1; }; \
      echo ">>> SHA-512 verifie"; \
    fi; \
    mkdir -p "$HADOOP_HOME" /hadoop/dfs/name /hadoop/dfs/data /hadoop/tmp; \
    tar -xzf /downloads/hadoop.tar.gz -C "$HADOOP_HOME" --strip-components=1

# --- HBase (serveur + client, pour les jobs MapReduce -> HBase) ---
RUN --mount=type=cache,target=/downloads \
    set -eu; \
    URL="https://archive.apache.org/dist/hbase/${HBASE_VERSION}/hbase-${HBASE_VERSION}-bin.tar.gz"; \
    echo ">>> Telechargement HBase ${HBASE_VERSION}"; \
    curl -fL --retry 5 --retry-delay 5 --retry-all-errors -C - -o /downloads/hbase.tar.gz "$URL"; \
    EXP=$(curl -fsL --retry 3 "$URL.sha512" | grep -oE '[0-9a-fA-F]{128}' | head -n1 || true); \
    if [ -n "$EXP" ]; then \
      [ "$EXP" = "$(sha512sum /downloads/hbase.tar.gz | cut -d' ' -f1)" ] \
        || { echo "ERREUR: integrite HBase invalide"; exit 1; }; \
      echo ">>> SHA-512 verifie"; \
    fi; \
    mkdir -p "$HBASE_HOME"; \
    tar -xzf /downloads/hbase.tar.gz -C "$HBASE_HOME" --strip-components=1

# --- Configs du projet : COPY fusionne, il n'efface pas les fichiers par défaut ---
COPY config/ /opt/hadoop/etc/hadoop/
COPY hbase-conf/ /opt/hbase/conf/
RUN sed -i 's/\r$//' /opt/hbase/conf/hbase-env.sh

WORKDIR /workspace