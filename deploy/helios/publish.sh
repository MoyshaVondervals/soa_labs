#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
public="$HOME/public_html/soa-lab3"
mkdir -p "$public"
cp "$SOA_HOME/deploy/public/index.php" "$SOA_HOME/deploy/public/.htaccess" "$public/"
chmod 755 "$public"
chmod 644 "$public/index.php" "$public/.htaccess"
echo "$PUBLIC_BASE_URL/"

if [ -f "$SOA_HOME/run/lab2-retired" ]; then
  legacy="$HOME/public_html/soa1-worker-hr"
  mkdir -p "$legacy"
  cp "$public/index.php" "$legacy/index.php"
  sed 's@/~s409361/soa-lab3/@/~s409361/soa1-worker-hr/@' "$public/.htaccess" > "$legacy/.htaccess"
  chmod 755 "$legacy"
  chmod 644 "$legacy/index.php" "$legacy/.htaccess"
fi
