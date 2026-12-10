# ============================================================================
# GitPulse - image unique Hadoop 3.4.3 + HBase 2.6.7 (partagee par les services)
#
# - AUCUNE archive dans Git : les binaires sont telecharges pendant le build.
# - Telechargement robuste (reprise, 3 miroirs Apache, cache BuildKit) : un build
#   interrompu REPREND la ou il s'est arrete au lieu de tout recommencer.
# - Option hors-ligne : deposer les archives dans vendor/ (voir README).
# - Pas de ligne "# syntax=" (evite un appel reseau a Docker Hub), pas d'apt-get.
# ============================================================================
FROM eclipse-temurin:17-jdk@sha256:91011320978c10ec51d2cde1eb6f616db6d2a739a0e521096c343dd3fed9abe6

ARG HADOOP_VERSION=3.4.3
ARG HBASE_VERSION=2.6.7

ENV HADOOP_VERSION=${HADOOP_VERSION} \
    HBASE_VERSION=${HBASE_VERSION} \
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

COPY docker/fetch-and-extract.sh /usr/local/bin/fetch-and-extract.sh
# vendor/ : archives optionnelles (hors-ligne). Contient au moins .gitkeep,
# donc le COPY ne echoue jamais.
COPY vendor/ /vendor/

RUN sed -i 's/\r$//' /usr/local/bin/fetch-and-extract.sh \
 && chmod +x /usr/local/bin/fetch-and-extract.sh \
 && mkdir -p /hadoop/dfs/name /hadoop/dfs/data /hadoop/tmp

# --- Hadoop (couche separee : un echec HBase ne relance pas Hadoop) ----------
RUN --mount=type=cache,id=gitpulse-dl,target=/dl \
    fetch-and-extract.sh \
      "hadoop/common/hadoop-${HADOOP_VERSION}/hadoop-${HADOOP_VERSION}.tar.gz" \
      "hadoop-${HADOOP_VERSION}.tar.gz" "$HADOOP_HOME" \
 && rm -rf "$HADOOP_HOME/share/doc" \
           "$HADOOP_HOME"/share/hadoop/tools/lib/bundle-*.jar \
           "$HADOOP_HOME"/share/hadoop/tools/lib/aws-java-sdk-bundle-*.jar

# --- HBase : DOIT etre la variante "-hadoop3-bin" --------------------------
RUN --mount=type=cache,id=gitpulse-dl,target=/dl \
    fetch-and-extract.sh \
      "hbase/${HBASE_VERSION}/hbase-${HBASE_VERSION}-hadoop3-bin.tar.gz" \
      "hbase-${HBASE_VERSION}-hadoop3-bin.tar.gz" "$HBASE_HOME" \
 && rm -rf "$HBASE_HOME/docs"

# Garde-fou : le build ECHOUE si HBase embarque du Hadoop 2.x
# (cause de "object is not an instance of declaring class" dans RecoverLeaseFSUtils)
RUN ls "$HBASE_HOME"/lib/hadoop-common-3.*.jar >/dev/null \
 && ! ls "$HBASE_HOME"/lib/hadoop-common-2.*.jar 2>/dev/null \
 && echo "OK : HBase embarque Hadoop 3.x"

COPY config/ /opt/hadoop/etc/hadoop/
COPY hbase-conf/ /opt/hbase/conf/
RUN sed -i 's/\r$//' /opt/hbase/conf/hbase-env.sh /opt/hadoop/etc/hadoop/*.xml /opt/hbase/conf/*.xml

WORKDIR /workspace