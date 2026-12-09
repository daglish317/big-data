# Environnement de démarrage des démons HBase (lu AVANT le lancement de la JVM)

export JAVA_HOME=${JAVA_HOME:-/opt/java/openjdk}

# ZooKeeper tourne dans son propre conteneur : HBase ne doit pas en lancer un second
export HBASE_MANAGES_ZK=false

# HBase lit core-site.xml / hdfs-site.xml du cluster -> ses HFiles vont sur HDFS (répliqués)
export HADOOP_CONF_DIR=${HADOOP_CONF_DIR:-/opt/hadoop/etc/hadoop}

# Taille du tas, surchargeable par le docker-compose (Master 320 Mo, RS 512 Mo)
export HBASE_HEAPSIZE=${HBASE_HEAPSIZE:-512}

# HBase utilise le classpath Hadoop du cluster
export HBASE_DISABLE_HADOOP_CLASSPATH_LOOKUP=false

# JDK 17 : l'accès réflexif aux internals du JDK est fermé par défaut depuis Java 16
export HBASE_OPTS="$HBASE_OPTS --add-opens java.base/java.nio=ALL-UNNAMED --add-opens java.base/sun.nio.ch=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.util.concurrent=ALL-UNNAMED -Dio.netty.tryReflectionSetAccessible=true"