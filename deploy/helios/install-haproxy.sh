#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/environment.sh"
[ ! -x "$SOA_HOME/haproxy" ] || exit 0
mkdir -p "$SOA_HOME/src" "$SOA_HOME/logs"
cd "$SOA_HOME/src"
if [ ! -f haproxy-3.0.30.tar.gz ]; then
  curl -fLo haproxy-3.0.30.tar.gz https://www.haproxy.org/download/3.0/src/haproxy-3.0.30.tar.gz
fi
[ "$(sha256 -q haproxy-3.0.30.tar.gz)" = a7c594a1985936890737219ae2d7c3769346a92a2f536522b8b3abc540d7a608 ]
if [ ! -x "$SOA_HOME/haproxy" ]; then
  tar xf haproxy-3.0.30.tar.gz
  cd haproxy-3.0.30
  gmake -j2 TARGET=freebsd USE_OPENSSL=1 USE_ZLIB=1 > "$SOA_HOME/logs/haproxy-build.log" 2>&1
  cp haproxy "$SOA_HOME/haproxy"
fi
