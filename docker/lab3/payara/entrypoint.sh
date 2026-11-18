#!/usr/bin/env bash
set -euo pipefail
asadmin=/opt/payara6/bin/asadmin
config=/opt/payara6/glassfish/domains/domain1/config
if [ ! -f /opt/.configured ]; then
  keytool -importkeystore -noprompt -srckeystore /opt/tls/server.p12 -srcstoretype PKCS12 -srcstorepass:env TLS_PASSWORD \
    -srcalias soa-lab3 -destkeystore "$config/keystore.p12" -deststoretype PKCS12 \
    -deststorepass changeit -destkeypass changeit -destalias soa-lab3
  sed -i 's/<config name="server-config">/<config name="server-config"><ejb-container\/><monitoring-service><module-monitoring-levels ejb-container="HIGH"\/><\/monitoring-service>/' "$config/domain.xml"
  $asadmin start-domain domain1
  $asadmin set configs.config.server-config.network-config.protocols.protocol.http-listener-2.ssl.cert-nickname=soa-lab3
  $asadmin set configs.config.server-config.network-config.network-listeners.network-listener.http-listener-1.enabled=false
  $asadmin set "configs.config.server-config.network-config.network-listeners.network-listener.http-listener-2.port=${HR_PORT}"
  $asadmin set "configs.config.server-config.ejb-container.steady-pool-size=${EJB_POOL_MIN:-2}"
  $asadmin set "configs.config.server-config.ejb-container.max-pool-size=${EJB_POOL_MAX:-32}"
  $asadmin set "configs.config.server-config.ejb-container.pool-resize-quantity=${EJB_POOL_RESIZE:-2}"
  $asadmin set "configs.config.server-config.ejb-container.pool-idle-timeout-in-seconds=${EJB_POOL_IDLE:-60}"
  $asadmin set configs.config.server-config.monitoring-service.module-monitoring-levels.ejb-container=HIGH
  $asadmin stop-domain domain1
  touch /opt/.configured
fi
cp /deploy/hr.ear /opt/payara6/glassfish/domains/domain1/autodeploy/
exec $asadmin start-domain --verbose domain1
