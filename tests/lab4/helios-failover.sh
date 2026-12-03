#!/usr/bin/env bash
# Run on Helios. --status only displays HAProxy health.
set -euo pipefail
cd "$HOME/soa-lab4"

nodes() {
  printf 'show stat\n' | nc -U run/haproxy.sock |
    awk -F, '$1=="hr_nodes" && ($2=="hr-1" || $2=="hr-2") {print $2, $18}'
}
wait_node() {
  local expected=$1 state
  for ((i=0; i<60; i++)); do
    state=$(nodes)
    if grep -Fxq "hr-2 $expected" <<<"$state" && grep -Fxq 'hr-1 UP' <<<"$state"; then
      printf '%s\n' "$state"
      return 0
    fi
    sleep 1
  done
  printf '%s\n' "$state" >&2
  return 1
}

if [[ ${1:-} == --status ]]; then nodes; exit; fi
wait_node UP
pidfile=domains/hr-2/config/pid
pid=$(cat "$pidfile")
is_hr2() {
  [[ "$pid" =~ ^[0-9]+$ && "$(cat "$pidfile")" == "$pid" &&
     "$(ps -ww -p "$pid" -o command=)" == *"$HOME/soa-lab4/domains/hr-2"* ]]
}
restore() {
  if is_hr2; then kill -CONT "$pid"; fi
}
is_hr2 || { echo 'Cannot verify the hr-2 process' >&2; exit 1; }
trap restore EXIT
trap 'exit 1' HUP INT TERM
kill -STOP "$pid"
wait_node DOWN
for n in 1 2 3 4; do
  headers=$(curl -sS --max-time 15 --cacert tls/server.crt -X PATCH -D - -o /dev/null \
    https://localhost:35943/hr/fire/1)
  printf '%s\n' "$headers" | tr -d '\r' | grep -Ei '^(HTTP/|X-HR-Node:|Location:)'
  grep -Eq '^HTTP/[^ ]+ 307' <<<"$headers"
  printf '%s\n' "$headers" | tr -d '\r' | grep -Eiq '^X-HR-Node: *hr-1$'
done
restore
wait_node UP
trap - EXIT HUP INT TERM
