#!/usr/bin/env bash
set -euo pipefail
exec java -Xms64m -Xmx256m -Djavax.net.ssl.trustStore="${TRUST_STORE:-/opt/tls/trust.p12}" -Djavax.net.ssl.trustStorePassword="$TLS_PASSWORD" -jar "$1"
