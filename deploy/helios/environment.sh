#!/usr/bin/env bash
set -euo pipefail
ulimit -s 1024
export SOA_HOME="${SOA_HOME:-$HOME/soa-lab3}"
export JAVA_HOME=/usr/local/openjdk17
export PATH="$JAVA_HOME/bin:/usr/local/bin:$PATH"
export PAYARA_HOME="${PAYARA_HOME:-$SOA_HOME/payara}"
export PUBLIC_BASE_URL="${PUBLIC_BASE_URL:-https://se.ifmo.ru/~s409361/soa-lab3}"
export WORKER_INSTANCES="${WORKER_INSTANCES:-1}"
export BIND_ADDRESS=127.0.0.1
export SERVICE_HOST=localhost
export CONFIG_SERVER_URL=https://localhost:18888
export EUREKA_URL=https://localhost:18761/eureka/
export APP_HR_MAX_CONCURRENT_MOVES=2
export HR_BALANCER_URL=https://localhost:18446
export TLS_KEY_STORE="file:$SOA_HOME/tls/server.p12"
export CONFIG_REPOSITORY="file:$SOA_HOME/config-repo"
export WORKER_BASE_URL=https://localhost:18543
export WORKER_PUBLIC_BASE_URL="$PUBLIC_BASE_URL"
export WORKER_TRUSTSTORE="$SOA_HOME/tls/trust.p12"
export APP_CORS_ORIGIN=https://se.ifmo.ru
if [ "${SOA_SKIP_DATABASE:-0}" != 1 ]; then
export DB_URL='jdbc:postgresql://pg:5432/studs?currentSchema=s409361'
export SPRING_JPA_HIBERNATE_NAMING_PHYSICAL_STRATEGY=lab.worker.config.IsolatedTableNamingStrategy
export DB_USER="$(id -un)"
export DB_PASSWORD="$(python3.11 - <<'PY'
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
fi
if [ -f "$SOA_HOME/secrets.env" ]; then source "$SOA_HOME/secrets.env"; fi
export WORKER_TRUSTSTORE_PASSWORD="${TLS_PASSWORD:-}"
