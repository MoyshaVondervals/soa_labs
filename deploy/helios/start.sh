#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
cd "$SOA_HOME"
if [ ! -f run/resource-guard.pid ] || ! kill -0 "$(< run/resource-guard.pid)" 2>/dev/null; then
  daemon -p "$SOA_HOME/run/resource-guard.pid" -o "$SOA_HOME/logs/resource-guard.log" -f \
    python3.11 "$SOA_HOME/deploy/resource-guard.py"
fi
cleanup_failed_start() {
  status=$?
  if [ "$status" -ne 0 ]; then
    python3.11 "$SOA_HOME/deploy/resource-guard.py" --stop
  fi
}
trap cleanup_failed_start EXIT
export JAVA_TOOL_OPTIONS='-Xms16m -Xmx96m -Xss512k -XX:+UseSerialGC -XX:CompressedClassSpaceSize=32m -XX:ReservedCodeCacheSize=48m -XX:ActiveProcessorCount=1'
wait_budget() {
  local required=$1
  for attempt in $(seq 1 45); do
    if python3.11 "$SOA_HOME/deploy/resource-guard.py" --check "$required"; then return; fi
    sleep 2
  done
  echo "Insufficient thread budget for next service" >&2
  return 1
}
start_cloud() {
  local name=$1 port=$2
  if [ -f "run/$name.pid" ] && kill -0 "$(< "run/$name.pid")" 2>/dev/null; then return; fi
  wait_budget 30
  daemon -p "$SOA_HOME/run/$name.pid" -o "$SOA_HOME/logs/$name.log" -f bash "$SOA_HOME/deploy/cloud.sh" "$name" "$port"
}
ready() {
  local url=$1 method=${2:-GET} service=${3:-} port=${4:-} expected=${5:-200} code
  for attempt in $(seq 1 600); do
    code=$(curl -X "$method" --noproxy '*' --silent --output /dev/null --write-out '%{http_code}' --connect-timeout 2 --max-time 3 --cacert tls/server.crt "$url") || code=000
    if [ "$code" = "$expected" ]; then return; fi
    if [ -n "$service" ] && { [ ! -f "run/$service.pid" ] || ! kill -0 "$(< "run/$service.pid")" 2>/dev/null; }; then
      echo "Service exited during startup: $service" >&2
      return 1
    fi
    sleep 1
  done
  echo "Startup timed out: $url" >&2
  exit 1
}
for node in 1 2; do
  export HR_NODE="hr-$node"
  if [ "$(curl --noproxy '*' --silent --output /dev/null --write-out '%{http_code}' --connect-timeout 1 --max-time 2 --cacert tls/server.crt \
      -X OPTIONS "https://localhost:$((20081 + node * 1000))/hr/fire/1" || true)" != 204 ]; then
  if ! "$PAYARA_HOME/bin/asadmin" list-domains --domaindir "$SOA_HOME/domains" | grep -q "hr-$node running"; then
    wait_budget 80
    "$PAYARA_HOME/bin/asadmin" start-domain --domaindir "$SOA_HOME/domains" "hr-$node"
  fi
  fi
  if [ ! -f "run/hr-$node.cache-shared" ]; then
    "$PAYARA_HOME/bin/asadmin" stop-domain --domaindir "$SOA_HOME/domains" "hr-$node"
    python3.11 deploy/share-caches.py
    wait_budget 80
    "$PAYARA_HOME/bin/asadmin" start-domain --domaindir "$SOA_HOME/domains" "hr-$node"
    touch "run/hr-$node.cache-shared"
  fi
  digest="$(sha256 -q "$SOA_HOME/dist/hr.ear")"
  if [ ! -f "run/hr-$node.sha256" ] || [ "$(< "run/hr-$node.sha256")" != "$digest" ]; then
    "$PAYARA_HOME/bin/asadmin" --host 127.0.0.1 --port "$((20048 + node * 1000))" deploy --force=true --name hr "$SOA_HOME/dist/hr.ear"
    printf '%s\n' "$digest" > "run/hr-$node.sha256"
  fi
  ready "https://localhost:$((20081 + node * 1000))/hr/fire/1" OPTIONS '' '' 204
done
start_cloud config-service 18888
ready https://localhost:18888/actuator/health GET config-service 18888
start_cloud discovery-service 18761
ready https://localhost:18761/actuator/health GET discovery-service 18761
start_cloud worker-1 18444
ready https://localhost:18444/actuator/health GET worker-1 18444
if [ "$WORKER_INSTANCES" -ge 2 ]; then
  start_cloud worker-2 18445
  ready https://localhost:18445/actuator/health GET worker-2 18445
fi
if [ ! -f run/haproxy.pid ] || ! kill -0 "$(< run/haproxy.pid)" 2>/dev/null; then
  ./haproxy -c -f haproxy.cfg
  ./haproxy -D -f haproxy.cfg -p "$SOA_HOME/run/haproxy.pid"
fi
start_cloud api-gateway 18543
ready https://localhost:18543/actuator/health GET api-gateway 18543
echo "$PUBLIC_BASE_URL/"
