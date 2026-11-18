#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
compose=(docker compose -f docker/lab3/compose.yaml)
restore() {
  "${compose[@]}" start worker-2 hr-2
}
trap restore EXIT
"${compose[@]}" stop worker-2 hr-2
for attempt in $(seq 1 30); do
  if python3 tests/lab3/check.py --worker-nodes 1 --hr-nodes 1 > .local/lab3/failover.log 2>&1; then
    cat .local/lab3/failover.log
    exit 0
  fi
  sleep 2
done
cat .local/lab3/failover.log
exit 1
