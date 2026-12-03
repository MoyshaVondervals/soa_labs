#!/usr/bin/env bash
set -euo pipefail
umask 077
source "$(dirname "$0")/environment.sh"
cd "$SOA_HOME"
mkdir -p tls domains logs run
if [ ! -x "$PAYARA_HOME/bin/asadmin" ]; then
  if [[ "$SOA_LAB" == soa-lab4 ]]; then
    echo "Missing $PAYARA_HOME/bin/asadmin; stage Payara 6 in $PAYARA_HOME before setup" >&2
    exit 1
  fi
  python3.11 "$SOA_HOME/deploy/prepare-payara.py"
fi
python3.11 - <<'PYJAVA'
import os
from pathlib import Path
import re
p = Path(os.environ['PAYARA_HOME']) / 'glassfish/config/asenv.conf'
s = p.read_text()
value = 'AS_JAVA=' + os.environ['JAVA_HOME']
s, count = re.subn(r'(?m)^AS_JAVA=.*$', value, s)
if not count:
    s += '\n' + value + '\n'
p.write_text(s)
p = Path(os.environ['PAYARA_HOME']) / 'glassfish/config/osgi.properties'
s = p.read_text()
key = 'org.apache.felix.eventadmin.ThreadPoolSize'
s, count = re.subn(r'(?m)^' + re.escape(key) + r'=.*$', key + '=2', s)
if not count:
    s += '\n' + key + '=2\n'
p.write_text(s)
PYJAVA
if [ ! -f secrets.env ]; then
  printf 'export TLS_PASSWORD=%s\n' "$(openssl rand -hex 24)" > secrets.env
fi
source secrets.env
export JAVA_TOOL_OPTIONS='-Xms16m -Xmx96m -Xss512k -XX:+UseSerialGC -XX:CompressedClassSpaceSize=32m -XX:ReservedCodeCacheSize=48m -XX:ActiveProcessorCount=1'
if [ ! -f tls/server.p12 ]; then
  keytool -genkeypair -alias "$SOA_LAB" -keyalg RSA -keysize 2048 -validity 825 \
    -dname "CN=localhost,OU=$SOA_LAB,O=ITMO" -ext 'SAN=dns:localhost,dns:helios.cs.ifmo.ru,ip:127.0.0.1' \
    -keystore tls/server.p12 -storetype PKCS12 -storepass:env TLS_PASSWORD
fi
if [[ ! -s tls/server.crt ]]; then
  keytool -exportcert -rfc -alias "$SOA_LAB" -keystore tls/server.p12 -storepass:env TLS_PASSWORD -file tls/server.crt
fi
if [[ ! -s tls/trust.p12 ]]; then
  keytool -importcert -noprompt -alias "$SOA_LAB" -file tls/server.crt -keystore tls/trust.p12 -storetype PKCS12 -storepass:env TLS_PASSWORD
fi
if [[ ! -s tls/server.pem ]]; then
  openssl pkcs12 -in tls/server.p12 -passin env:TLS_PASSWORD -nodes -out tls/server.pem
fi
psql -h pg -d studs -U "$DB_USER" -v ON_ERROR_STOP=1 -c 'SELECT 1' > logs/schema.log
for node in 1 2; do
  if [ ! -f "domains/hr-$node/config/domain.xml" ]; then
    cp -R "$PAYARA_HOME/glassfish/domains/domain1" "domains/hr-$node"
  fi
  if ! keytool -list -alias "$SOA_LAB" -keystore "domains/hr-$node/config/keystore.p12" -storepass changeit >/dev/null 2>&1; then
    keytool -importkeystore -noprompt -srckeystore tls/server.p12 -srcstoretype PKCS12 -srcstorepass:env TLS_PASSWORD \
      -srcalias "$SOA_LAB" -destkeystore "domains/hr-$node/config/keystore.p12" -deststoretype PKCS12 \
      -deststorepass changeit -destkeypass changeit -destalias "$SOA_LAB"
  fi
done
python3.11 deploy/configure.py
chmod 600 secrets.env tls/*.p12 tls/server.pem
if [[ "$SOA_LAB" == soa-lab4 ]]; then
  chmod 700 tls
else
  chmod 755 "$SOA_HOME" tls
fi
chmod 644 tls/server.crt
