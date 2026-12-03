#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
cd "$SOA_HOME"
export SERVER_PORT="$2"
export INSTANCE_ID="$1:$2"
if [[ "$1" == worker* ]]; then
  jar=worker
  export EUREKA_CLIENT_FETCH_REGISTRY=false
else jar="$1"; fi
heap=64
if [[ "$1" == worker* ]]; then heap=96; fi
threads=2
if [[ "$1" == worker* ]]; then threads=3; fi
if [ "$1" = api-gateway ]; then
  threads=4
  export EUREKA_CLIENT_REGISTER_WITH_EUREKA=false
fi
compilation=(-Xint)
if [[ "$SOA_LAB" == soa-lab4 ]]; then
  compilation=(-XX:TieredStopAtLevel=1 -XX:CICompilerCount=1)
fi
exec java "-Dsoa.home=$SOA_HOME" -Xms16m -Xmx"${heap}m" -Xss512k -XX:+UseSerialGC "${compilation[@]}" -XX:-UseNotificationThread -XX:MaxMetaspaceSize=96m -XX:CompressedClassSpaceSize=16m -XX:ReservedCodeCacheSize=32m -XX:ActiveProcessorCount=1 \
  -Dserver.tomcat.threads.max="$threads" -Dserver.tomcat.threads.min-spare=1 -Dhealth.config.enabled=false -Dspring.cloud.config.server.health.enabled=false \
  -Deureka.instance.instance-id="$INSTANCE_ID" \
  -Djavax.net.ssl.trustStore="$WORKER_TRUSTSTORE" \
  -Djavax.net.ssl.trustStorePassword="$TLS_PASSWORD" -jar "dist/$jar.jar"
