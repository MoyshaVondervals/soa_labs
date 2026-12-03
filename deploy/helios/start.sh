#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
source "$(dirname "$0")/background.sh"
cd "$SOA_HOME"
guard_active() {
  pid_matches run/resource-guard.pid "$SOA_HOME/deploy/resource-guard.py"
}
if ! guard_active; then
  background resource-guard python3.11 "$SOA_HOME/deploy/resource-guard.py"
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
    guard_active || { echo 'Resource guard stopped; aborting startup' >&2; return 1; }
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
  background "$name" bash "$SOA_HOME/deploy/cloud.sh" "$name" "$port"
}
ready() {
  local url=$1 method=${2:-GET} service=${3:-} port=${4:-} expected=${5:-200} code
  for attempt in $(seq 1 600); do
    guard_active || { echo 'Resource guard stopped; aborting readiness check' >&2; return 1; }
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
  hr_url="https://localhost:$((HR_PORT_BASE + 81 + node * HR_PORT_STEP))"
  hr_path=/hr/fire/1 hr_method=OPTIONS hr_status=204
  if [[ "$SOA_LAB" == soa-lab4 ]]; then hr_path='/soap/hr?wsdl' hr_method=GET hr_status=200; fi
  if ! pid_matches "domains/hr-$node/config/pid" "$SOA_HOME/domains/hr-$node" &&
    [ "$(curl --noproxy '*' --silent --output /dev/null --write-out '%{http_code}' --connect-timeout 1 --max-time 2 --cacert tls/server.crt \
      -X "$hr_method" "$hr_url$hr_path" || true)" != "$hr_status" ]; then
  if ! "$PAYARA_HOME/bin/asadmin" list-domains --domaindir "$SOA_HOME/domains" | grep -q "hr-$node running"; then
    wait_budget 80
    "$PAYARA_HOME/bin/asadmin" start-domain --domaindir "$SOA_HOME/domains" "hr-$node"
  fi
  fi
  if [[ ! -f "run/hr-$node.cache-shared" ]]; then
    "$PAYARA_HOME/bin/asadmin" stop-domain --domaindir "$SOA_HOME/domains" "hr-$node"
    python3.11 deploy/share-caches.py "hr-$node"
    wait_budget 80
    "$PAYARA_HOME/bin/asadmin" start-domain --domaindir "$SOA_HOME/domains" "hr-$node"
    touch "run/hr-$node.cache-shared"
  fi
  digest="$(sha256 -q "$SOA_HOME/dist/hr.ear")"
  if [ ! -f "run/hr-$node.sha256" ] || [ "$(< "run/hr-$node.sha256")" != "$digest" ]; then
    "$PAYARA_HOME/bin/asadmin" --host 127.0.0.1 --port "$((HR_PORT_BASE + 48 + node * HR_PORT_STEP))" deploy --force=true --name hr "$SOA_HOME/dist/hr.ear"
    printf '%s\n' "$digest" > "run/hr-$node.sha256"
  fi
  ready "$hr_url$hr_path" "$hr_method" '' '' "$hr_status"
done
proxy_marker=haproxy
if [[ "$SOA_LAB" == soa-lab4 ]]; then proxy_marker="-f $SOA_HOME/haproxy.cfg"; fi
if ! pid_matches run/haproxy.pid "$proxy_marker"; then
  ./haproxy -c -f haproxy.cfg
  background haproxy "$SOA_HOME/haproxy" -db -f "$SOA_HOME/haproxy.cfg"
fi
if [[ "$SOA_LAB" == soa-lab4 ]]; then
  if ! pid_matches run/mule.pid "-Dmule.base=$SOA_HOME/mule-base "; then
    wait_budget 35
    background mule bash "$SOA_HOME/deploy/mule.sh"
  fi
  ready "$MULE_URL/hr/fire/1" PATCH mule '' 307
fi
if [[ "$SOA_COMPACT_CLOUD" == true ]]; then
  if ! pid_matches run/cloud-compact.pid "-Dsoa.home=$SOA_HOME "; then
    wait_budget 55
    background cloud-compact bash "$SOA_HOME/deploy/cloud-compact.sh"
  fi
  for port in "$CONFIG_PORT" "$DISCOVERY_PORT" "$WORKER_PORT" "$GATEWAY_PORT"; do
    ready "https://localhost:$port/actuator/health" GET cloud-compact
  done
  if [[ "$WORKER_INSTANCES" == 2 ]]; then
    ready "https://localhost:$((WORKER_PORT+1))/actuator/health" GET cloud-compact
  fi
  ready "https://localhost:$GATEWAY_PORT/api/workers" GET cloud-compact
else
  start_cloud config-service "$CONFIG_PORT"
  ready "$CONFIG_SERVER_URL/actuator/health" GET config-service
  start_cloud discovery-service "$DISCOVERY_PORT"
  ready "https://localhost:$DISCOVERY_PORT/actuator/health" GET discovery-service
  start_cloud worker-1 "$WORKER_PORT"
  ready "https://localhost:$WORKER_PORT/actuator/health" GET worker-1
  if [ "$WORKER_INSTANCES" -ge 2 ]; then
    start_cloud worker-2 "$((WORKER_PORT+1))"
    ready "https://localhost:$((WORKER_PORT+1))/actuator/health" GET worker-2
  fi
  start_cloud api-gateway "$GATEWAY_PORT"
  ready "https://localhost:$GATEWAY_PORT/actuator/health" GET api-gateway
fi
echo "$PUBLIC_BASE_URL/"
