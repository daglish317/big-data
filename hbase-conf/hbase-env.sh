export JAVA_HOME=${JAVA_HOME:-/opt/java/openjdk}
export HBASE_MANAGES_ZK=false
export HADOOP_CONF_DIR=${HADOOP_CONF_DIR:-/opt/hadoop/etc/hadoop}
export HBASE_HEAPSIZE=${HBASE_HEAPSIZE:-512}

# HBase utilise SON client Hadoop 3 embarque (coherent avec son code de
# reflexion : recuperation de bail, WAL). Il ne lit que la CONFIGURATION
# du cluster via HADOOP_CONF_DIR. Melanger les jars des deux versions
# provoque un echec de reflexion dans RecoverLeaseFSUtils.
export HBASE_DISABLE_HADOOP_CLASSPATH_LOOKUP=true

# JDK 17 : acces reflexif requis par HBase/Netty
export HBASE_OPTS="$HBASE_OPTS --add-opens java.base/java.nio=ALL-UNNAMED --add-opens java.base/sun.nio.ch=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.util.concurrent=ALL-UNNAMED -Dio.netty.tryReflectionSetAccessible=true"