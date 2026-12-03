#!/usr/bin/env bash
set -euo pipefail
export SOA_SKIP_DATABASE=1
source "$(dirname "$0")/environment.sh"
source "$(dirname "$0")/background.sh"
cd "$SOA_HOME"
python3.11 "$SOA_HOME/deploy/resource-guard.py" --stop
if pid_matches run/resource-guard.pid "$SOA_HOME/deploy/resource-guard.py"; then
  kill "$(< run/resource-guard.pid)" 2>/dev/null || true
fi
export JAVA_TOOL_OPTIONS='-Xms16m -Xmx96m -Xss512k -XX:+UseSerialGC -XX:CompressedClassSpaceSize=32m -XX:ReservedCodeCacheSize=48m -XX:ActiveProcessorCount=1'
for node in 1 2; do
  if "$PAYARA_HOME/bin/asadmin" list-domains --domaindir "$SOA_HOME/domains" | grep -q "hr-$node running"; then
    "$PAYARA_HOME/bin/asadmin" stop-domain --domaindir "$SOA_HOME/domains" "hr-$node"
  fi
done
