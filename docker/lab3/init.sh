#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
env_file=docker/lab3/.env
if [ ! -f "$env_file" ]; then
  (umask 077; printf 'TLS_PASSWORD=%s\nDB_PASSWORD=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -hex 24)" > "$env_file")
fi
set -a
source "$env_file"
set +a
out=.local/lab3/tls
mkdir -p "$out"
if [ ! -f "$out/server.p12" ]; then
  keytool -genkeypair -alias soa-lab3 -keyalg RSA -keysize 2048 -validity 825 \
    -dname 'CN=localhost, OU=SOA lab3, O=ITMO' \
    -ext 'SAN=dns:localhost,dns:config-service,dns:discovery-service,dns:api-gateway,dns:worker-1,dns:worker-2,dns:hr-1,dns:hr-2,dns:haproxy,ip:127.0.0.1' \
    -keystore "$out/server.p12" -storetype PKCS12 -storepass:env TLS_PASSWORD
  keytool -exportcert -rfc -alias soa-lab3 -keystore "$out/server.p12" -storepass:env TLS_PASSWORD -file "$out/server.crt"
  keytool -importcert -noprompt -alias soa-lab3 -file "$out/server.crt" -keystore "$out/trust.p12" -storetype PKCS12 -storepass:env TLS_PASSWORD
  openssl pkcs12 -in "$out/server.p12" -passin env:TLS_PASSWORD -nodes -out "$out/server.pem"
  chmod 600 "$out"/*.p12 "$out/server.pem"
fi

# Give the new HTTPS listener its own identity, including on existing stands.
if [ ! -f "$out/mule.p12" ]; then
  keytool -genkeypair -alias mule -keyalg RSA -keysize 2048 -validity 825 \
    -dname 'CN=mule' -ext 'SAN=dns:mule,dns:localhost' -keystore "$out/mule.p12" \
    -storetype PKCS12 -storepass:env TLS_PASSWORD
fi
keytool -exportcert -rfc -alias mule -keystore "$out/mule.p12" \
  -storepass:env TLS_PASSWORD -file "$out/mule.crt"
cp "$out/trust.p12" "$out/gateway-trust.tmp.p12"
keytool -importcert -noprompt -alias mule -file "$out/mule.crt" \
  -keystore "$out/gateway-trust.tmp.p12" -storepass:env TLS_PASSWORD
mv "$out/gateway-trust.tmp.p12" "$out/gateway-trust.p12"
