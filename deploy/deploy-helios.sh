#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew build verifyOpenApi
host="${SOA_SSH_HOST:-s409361@helios.cs.ifmo.ru}"
port="${SOA_SSH_PORT:-2222}"
control="${TMPDIR:-/tmp}/soa-lab3-ssh"
ssh_args=(-p "$port" -o ControlMaster=auto -o ControlPersist=10m -o "ControlPath=$control")
scp_args=(-P "$port" -o "ControlPath=$control")
ssh "${ssh_args[@]}" "$host" 'mkdir -p soa-lab3/dist soa-lab3/deploy/public soa-lab3/config-repo soa-lab3/logs'
scp "${scp_args[@]}" deploy/helios/*.sh deploy/helios/*.py "$host:soa-lab3/deploy/"
scp "${scp_args[@]}" deploy/helios/public/index.php deploy/helios/public/.htaccess "$host:soa-lab3/deploy/public/"
scp "${scp_args[@]}" config-repo/*.yml "$host:soa-lab3/config-repo/"
ssh "${ssh_args[@]}" "$host" 'if [ -f soa-lab3/run/api-gateway.pid ]; then bash soa-lab3/deploy/stop.sh; fi'
scp "${scp_args[@]}" config-service/build/libs/config-service.jar discovery-service/build/libs/discovery-service.jar \
  api-gateway/build/libs/api-gateway.jar worker-service/build/libs/worker.jar hr-app/build/libs/hr.ear "$host:soa-lab3/dist/"
ssh "${ssh_args[@]}" "$host" 'bash soa-lab3/deploy/install-haproxy.sh && bash soa-lab3/deploy/setup.sh && bash soa-lab3/deploy/start.sh && bash soa-lab3/deploy/publish.sh'
mkdir -p .local/helios
scp "${scp_args[@]}" "$host:soa-lab3/tls/server.crt" .local/helios/lab3.crt
