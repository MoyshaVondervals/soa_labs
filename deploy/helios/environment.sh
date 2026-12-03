#!/usr/bin/env bash
set -euo pipefail
ulimit -s 1024
profile_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export SOA_HOME="${SOA_HOME:-$HOME/soa-lab3}"
if [[ "$profile_dir" == "$HOME/soa-lab4" ]]; then export SOA_HOME="$profile_dir"; fi
export SOA_LAB="${SOA_HOME##*/}"
if [[ "$SOA_LAB" == soa-lab4 ]]; then
  export GATEWAY_PORT=35943 CONFIG_PORT=35988 DISCOVERY_PORT=35961 WORKER_PORT=35944
  export HR_PROXY_PORT=35946 MULE_PORT=35947 HR_PORT_BASE=36000 HR_PORT_STEP=100
  export WORKER_TABLE_PREFIX=lab4_
  export SOA_COMPACT_CLOUD="${SOA_COMPACT_CLOUD:-true}"
else
  export GATEWAY_PORT=18543 CONFIG_PORT=18888 DISCOVERY_PORT=18761 WORKER_PORT=18444
  export HR_PROXY_PORT=18446 MULE_PORT=18447 HR_PORT_BASE=20000 HR_PORT_STEP=1000
  export SOA_COMPACT_CLOUD=false
fi
export JAVA_HOME=/usr/local/openjdk17
export PATH="$JAVA_HOME/bin:/usr/local/bin:$PATH"
export PAYARA_HOME="${PAYARA_HOME:-$SOA_HOME/payara}"
export PUBLIC_BASE_URL="${PUBLIC_BASE_URL:-https://se.ifmo.ru/~$(id -un)/$SOA_LAB}"
export WORKER_INSTANCES="${WORKER_INSTANCES:-1}"
export BIND_ADDRESS=127.0.0.1
export SERVICE_HOST=localhost
export CONFIG_SERVER_URL="https://localhost:$CONFIG_PORT"
export EUREKA_URL="https://localhost:$DISCOVERY_PORT/eureka/"
export APP_HR_MAX_CONCURRENT_MOVES=2
export HR_BALANCER_URL="https://localhost:$HR_PROXY_PORT"
export MULE_URL="https://localhost:$MULE_PORT"
if [[ "$SOA_LAB" == soa-lab4 ]]; then
  export WORKER_BRIDGE_SOAP_URL="$MULE_URL/internal/worker-bridge"
fi
export TLS_KEYSTORE="$SOA_HOME/tls/server.p12" TLS_TRUSTSTORE="$SOA_HOME/tls/trust.p12"
export WORKER_GATEWAY_HOST=localhost WORKER_GATEWAY_PORT="$GATEWAY_PORT"
export TLS_KEY_STORE="file:$SOA_HOME/tls/server.p12"
export CONFIG_REPOSITORY="file:$SOA_HOME/config-repo"
export WORKER_BASE_URL="https://localhost:$GATEWAY_PORT"
export WORKER_PUBLIC_BASE_URL="$PUBLIC_BASE_URL"
export WORKER_TRUSTSTORE="$SOA_HOME/tls/trust.p12"
export APP_CORS_ORIGIN=https://se.ifmo.ru
export PUBLIC_ORIGIN="$APP_CORS_ORIGIN"
if [ "${SOA_SKIP_DATABASE:-0}" != 1 ]; then
export DB_URL="jdbc:postgresql://pg:5432/studs?currentSchema=$(id -un)"
export SPRING_JPA_HIBERNATE_NAMING_PHYSICAL_STRATEGY=lab.worker.config.IsolatedTableNamingStrategy
export DB_USER="$(id -un)"
DB_PASSWORD="$(python3.11 - <<'PY'
from pathlib import Path
import re
import getpass
for line in (Path.home() / '.pgpass').read_text().splitlines():
    if not line or line.startswith('#'):
        continue
    parts = re.split(r'(?<!\\):', line)
    if len(parts) == 5 and parts[0] in ('pg', '*') and parts[2] in ('studs', '*') and parts[3] in (getpass.getuser(), '*'):
        print(re.sub(r'\\(.)', r'\1', parts[4]))
        break
else:
    raise SystemExit('No pg/studs credentials in ~/.pgpass')
PY
)"
export DB_PASSWORD
fi
if [ -f "$SOA_HOME/secrets.env" ]; then source "$SOA_HOME/secrets.env"; fi
export WORKER_TRUSTSTORE_PASSWORD="${TLS_PASSWORD:-}"
