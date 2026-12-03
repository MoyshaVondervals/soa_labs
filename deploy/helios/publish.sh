#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
public="$HOME/public_html/$SOA_LAB"
mkdir -p "$public"
cp "$SOA_HOME/deploy/public/index.php" "$public/"
sed "s@/~s409361/soa-lab3/@/~$(id -un)/$SOA_LAB/@" "$SOA_HOME/deploy/public/.htaccess" > "$public/.htaccess"
if [[ "$SOA_LAB" == soa-lab4 ]]; then
  cp "$SOA_HOME/tls/server.crt" "$public/gateway-ca.crt"
  chmod 644 "$public/gateway-ca.crt"
fi
chmod 755 "$public"
chmod 644 "$public/index.php" "$public/.htaccess"
echo "$PUBLIC_BASE_URL/"

if [[ "$SOA_LAB" == soa-lab3 && -f "$SOA_HOME/run/lab2-retired" ]]; then
  legacy="$HOME/public_html/soa1-worker-hr"
  mkdir -p "$legacy"
  cp "$public/index.php" "$legacy/index.php"
  sed 's@/~s409361/soa-lab3/@/~s409361/soa1-worker-hr/@' "$public/.htaccess" > "$legacy/.htaccess"
  chmod 755 "$legacy"
  chmod 644 "$legacy/index.php" "$legacy/.htaccess"
fi
