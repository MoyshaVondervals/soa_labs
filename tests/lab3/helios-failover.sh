#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
host="${SOA_SSH_HOST:-s409361@helios.cs.ifmo.ru}"
ssh_args=(-p "${SOA_SSH_PORT:-2222}")
if [ -n "${SOA_SSH_CONTROL:-}" ]; then ssh_args+=(-S "$SOA_SSH_CONTROL"); fi
restore() {
  ssh "${ssh_args[@]}" "$host" 'bash -c '\''kill -CONT "$(< soa-lab3/domains/hr-2/config/pid)"'\'''
}
trap restore EXIT
ssh "${ssh_args[@]}" "$host" 'bash -c '\''kill -STOP "$(< soa-lab3/domains/hr-2/config/pid)"'\'''
for attempt in $(seq 1 30); do
  if python3 tests/lab3/check.py --base https://se.ifmo.ru/~s409361/soa-lab3 --ca .local/helios/lab3.crt \
      --worker-nodes 1 --hr-nodes 1 --concurrency 2 > .local/helios/failover.log 2>&1; then
    cat .local/helios/failover.log
    exit 0
  fi
  sleep 2
done
cat .local/helios/failover.log
exit 1
