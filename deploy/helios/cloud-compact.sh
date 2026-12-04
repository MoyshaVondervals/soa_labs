#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
cd "$SOA_HOME"
# Helios login shells set a single-service metaspace cap. This JVM hosts four Spring contexts.
unset _JAVA_OPTIONS
exec "$JAVA_HOME/bin/java" "-Dsoa.home=$SOA_HOME" -Xms32m -Xmx256m -Xss512k \
  -Dorg.apache.tomcat.util.net.NioSelectorShared=false \
  -XX:+UseSerialGC -XX:-UseNotificationThread -XX:TieredStopAtLevel=1 -XX:CICompilerCount=1 \
  -XX:ActiveProcessorCount=1 -XX:MaxMetaspaceSize=224m -XX:CompressedClassSpaceSize=32m \
  -XX:ReservedCodeCacheSize=48m -jar dist/cloud-runner.jar
