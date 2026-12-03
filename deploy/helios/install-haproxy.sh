#!/usr/bin/env bash
set -euo pipefail
export SOA_SKIP_DATABASE=1
source "$(dirname "$0")/environment.sh"
[ ! -x "$SOA_HOME/haproxy" ] || exit 0
umask 077
mkdir -p "$SOA_HOME/logs"
work="$(mktemp -d /tmp/soa-haproxy.XXXXXXXX)"
trap 'rm -rf -- "$work"' EXIT
cd "$work"
archive=haproxy-3.0.30.tar.gz
if [[ "${1:-}" == --source-stdin ]]; then
  cat > "$archive"
elif [[ -f "$SOA_HOME/src/$archive" ]]; then
  cp "$SOA_HOME/src/$archive" "$archive"
else
  curl -fL --retry 2 --connect-timeout 10 -o "$archive" "https://www.haproxy.org/download/3.0/src/$archive"
fi
[ "$(sha256 -q "$archive")" = a7c594a1985936890737219ae2d7c3769346a92a2f536522b8b3abc540d7a608 ]
tar xf "$archive"
cd haproxy-3.0.30
gmake -j2 TARGET=freebsd USE_OPENSSL=1 USE_ZLIB=1 > "$SOA_HOME/logs/haproxy-build.log" 2>&1
install -m 700 haproxy "$SOA_HOME/haproxy.next"
mv "$SOA_HOME/haproxy.next" "$SOA_HOME/haproxy"
