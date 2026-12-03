#!/usr/bin/env bash
set -euo pipefail
umask 077
export SOA_SKIP_DATABASE=1
source "$(dirname "$0")/environment.sh"
export MULE_HOME="$SOA_HOME/runtime/mule-standalone-4.12.0"
export MULE_BASE="$SOA_HOME/mule-base"
artifact=mule-hr-1.0.0-mule-application.jar
test -s "$SOA_HOME/dist/$artifact"
mkdir -p "$MULE_BASE"/{apps,domains,conf,logs,services}
for config in "$MULE_HOME"/conf/*; do
  [[ -e "$MULE_BASE/conf/${config##*/}" ]] || cp "$config" "$MULE_BASE/conf/"
done
for service in "$MULE_HOME"/services/*; do
  name="${service##*/}"
  if [[ -d "$service" && ! -e "$MULE_BASE/services/$name" ]]; then
    ln -s "$service" "$MULE_BASE/services/$name"
  elif [[ -f "$service" && ! -e "$MULE_BASE/services/$name" && ! -d "$MULE_BASE/services/${name%.*}" ]]; then
    cp "$service" "$MULE_BASE/services/$name"
  fi
done
sed -e 's/^org.mule.runtime.scheduler.uber.threadPool.coreSize=.*/org.mule.runtime.scheduler.uber.threadPool.coreSize=1/' \
    -e 's/^org.mule.runtime.scheduler.uber.threadPool.maxSize=.*/org.mule.runtime.scheduler.uber.threadPool.maxSize=4/' \
    "$MULE_HOME/conf/scheduler-pools.conf" > "$MULE_BASE/conf/scheduler-pools.conf"
digest="$(sha256 -q "$SOA_HOME/dist/$artifact")"
if [[ ! -f "$MULE_BASE/app.sha256" || "$(< "$MULE_BASE/app.sha256")" != "$digest" ||
      ! -f "$MULE_BASE/apps/${artifact%.jar}-anchor.txt" ]]; then
  cp "$SOA_HOME/dist/$artifact" "$MULE_BASE/apps/$artifact.tmp"
  mv "$MULE_BASE/apps/$artifact.tmp" "$MULE_BASE/apps/$artifact"
  printf '%s\n' "$digest" > "$MULE_BASE/app.sha256"
fi
cd "$MULE_BASE"
unset JAVA_TOOL_OPTIONS
exec "$JAVA_HOME/bin/java" -Xms32m -Xmx256m -Xss512k -XX:+UseSerialGC \
  -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -XX:CICompilerCount=1 -XX:-UseNotificationThread \
  -Dmule.home="$MULE_HOME" -Dmule.base="$MULE_BASE" \
  -Dmule.http.client.maxRetries=0 -Dmule.tlsStores.filesystemLookup.enable=true \
  -Dmule.http.server.selectors.count=2 -Dmule.http.client.selectors.count=1 \
  -Dmule.schedulerPools.configFile="$MULE_BASE/conf/scheduler-pools.conf" \
  -Djava.net.preferIPv4Stack=true \
  -Dmule.bootstrap.container.wrapper.class=org.mule.runtime.module.boot.tanuki.internal.MuleContainerTanukiWrapper \
  --module-path "$MULE_HOME/lib/boot:$MULE_HOME/lib/boot/tanuki" \
  --add-modules java.se,org.mule.boot.tanuki,org.mule.runtime.boot.log4j,org.mule.runtime.logging,org.mule.runtime.jpms.utils,com.fasterxml.jackson.core \
  --add-opens java.base/java.lang=org.mule.runtime.jpms.utils \
  --add-opens java.base/java.lang.reflect=org.mule.runtime.jpms.utils \
  --add-opens java.base/java.lang.invoke=org.mule.runtime.jpms.utils \
  --add-opens java.sql/java.sql=org.mule.runtime.jpms.utils \
  --add-opens java.naming/javax.naming=org.mule.runtime.jpms.utils \
  --module org.mule.boot/org.mule.runtime.module.reboot.MuleContainerBootstrap
