#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
host="${SOA_SSH_HOST:-s408992@helios.cs.ifmo.ru}"
port="${SOA_SSH_PORT:-2222}"
bash deploy/cloud-runner/build.sh
dist=(
  config-service/build/libs/config-service.jar
  discovery-service/build/libs/discovery-service.jar
  api-gateway/build/libs/api-gateway.jar
  worker-service/build/libs/worker.jar
  hr-app/build/libs/hr.ear
  mule-hr/target/mule-hr-1.0.0-mule-application.jar
  build/cloud-runner/cloud-runner.jar
)
for file in "${dist[@]}"; do
  if [[ ! -s "$file" ]]; then echo "Missing build artifact: $file" >&2; exit 1; fi
done
ssh -p "$port" "$host" 'set -eu
  umask 077
  test -d "$HOME/soa-lab4/runtime/mule-standalone-4.12.0/lib/boot"
  mkdir -p "$HOME"/soa-lab4/{dist,config-repo,deploy/public,run,logs}'
scp -P "$port" deploy/helios/{environment,setup,start,stop,cloud,cloud-compact,mule,publish,install-haproxy,background}.sh \
  deploy/helios/{configure,prepare-payara,resource-guard,share-caches}.py "$host:soa-lab4/deploy/"
scp -P "$port" deploy/helios/public/{index.php,.htaccess} "$host:soa-lab4/deploy/public/"
scp -P "$port" config-repo/*.yml "$host:soa-lab4/config-repo/"
if ! ssh -p "$port" "$host" 'test -x ~/soa-lab4/payara/bin/asadmin'; then
  payara=.local/dist/payara.zip
  expected=4f8248f1fc2cedf14a829dbec73768bc824c2c418d60843c30a365a6ef76f486
  actual="$(openssl dgst -sha256 -r "$payara")"
  [[ "${actual%% *}" == "$expected" ]] || { echo "Unexpected Payara archive checksum" >&2; exit 1; }
  ssh -p "$port" "$host" 'set -eu
    umask 077
    cd "$HOME/soa-lab4"
    test ! -e payara
    stage=$(mktemp -d "$PWD/.payara.XXXXXXXX")
    trap '\''rm -rf -- "$stage"'\'' EXIT
    tar -xf - --strip-components 1 -C "$stage"
    test -x "$stage/bin/asadmin"
    mv "$stage" payara' < "$payara"
fi
if ! ssh -p "$port" "$host" 'test -x ~/soa-lab4/haproxy'; then
  if [[ -f .local/dist/haproxy-3.0.30.tar.gz ]]; then
    ssh -p "$port" "$host" 'bash ~/soa-lab4/deploy/install-haproxy.sh --source-stdin' < .local/dist/haproxy-3.0.30.tar.gz
  else
    curl -fsSL --retry 2 https://www.haproxy.org/download/3.0/src/haproxy-3.0.30.tar.gz |
      ssh -p "$port" "$host" 'bash ~/soa-lab4/deploy/install-haproxy.sh --source-stdin'
  fi
fi
for file in "${dist[@]}"; do
  name="${file##*/}"
  scp -P "$port" "$file" "$host:soa-lab4/dist/$name.next"
  ssh -p "$port" "$host" "mv soa-lab4/dist/$name.next soa-lab4/dist/$name"
done
ssh -p "$port" "$host" 'set -eu
  cd "$HOME/soa-lab4"
  lockf -t 0 run/deploy.lock bash -ec "
    if test -f run/resource-guard.pid; then bash deploy/stop.sh; fi
    bash deploy/setup.sh
    bash deploy/start.sh
    bash deploy/publish.sh
  "'
