import os
import re
import sys
from pathlib import Path
import xml.etree.ElementTree as ET

home = Path(os.environ['SOA_HOME'])
lab = os.environ['SOA_LAB']
port_base = int(os.environ['HR_PORT_BASE'])
port_step = int(os.environ['HR_PORT_STEP'])
nodes = [int(arg) for arg in sys.argv[1:]] or [1, 2]
if any(node not in (1, 2) for node in nodes):
    raise SystemExit('Expected Payara node 1 or 2')
for node in nodes:
    framework = home / f'domains/hr-{node}/config/osgi.properties'
    text = framework.read_text() if framework.exists() else (Path(os.environ['PAYARA_HOME']) / 'glassfish/config/osgi.properties').read_text()
    key = 'org.apache.felix.eventadmin.ThreadPoolSize'
    text, count = re.subn(r'(?m)^' + re.escape(key) + r'=.*$', key + '=2', text)
    if not count:
        text += '\n' + key + '=2\n'
    framework.write_text(text)
    path = home / f'domains/hr-{node}/config/domain.xml'
    tree = ET.parse(path)
    hazelcast = tree.getroot().find('hazelcast-runtime-configuration')
    if hazelcast is not None:
        hazelcast.set('enabled', 'false')
    config = tree.getroot().find("./configs/config[@name='server-config']")
    server = tree.getroot().find("./servers/server[@name='server']")
    identity = server.find("system-property[@name='hr.node']")
    if identity is None:
        identity = ET.SubElement(server, 'system-property', {'name': 'hr.node'})
    identity.set('value', f'hr-{node}')
    for element in tree.getroot().iter('hazelcast-config-specific-configuration'):
        element.set('enabled', 'false')
    executor = config.find('payara-executor-service-configuration')
    if executor is None:
        executor = ET.SubElement(config, 'payara-executor-service-configuration')
    executor.set('thread-pool-executor-core-pool-size', '1')
    executor.set('thread-pool-executor-max-pool-size', '4')
    executor.set('scheduled-thread-pool-executor-core-pool-size', '1')
    for prop in tree.getroot().iter('system-property'):
        if prop.get('name') == 'JMS_PROVIDER_PORT':
            prop.set('value', str(port_base + 76 + node * port_step))
    config.set('dynamic-reconfiguration-enabled', 'false')
    ports = {4848: 20048, 8080: 20080, 8181: 20081, 7676: 20076, 3700: 20037,
             3820: 20038, 3920: 20039, 8686: 20086, 6666: 20066, 9009: 20009,
             4900: 20049, 5900: 20059}
    for element in config.iter():
        for key, value in list(element.attrib.items()):
            if key.endswith('port') and value.isdigit() and int(value) in ports:
                element.set(key, str(ports[int(value)] - 20000 + port_base + node * port_step))
    for connector in config.findall('./admin-service/jmx-connector'):
        connector.set('enabled', 'false')
        connector.set('address', '127.0.0.1')
    if lab == 'soa-lab4':
        # Let the web engine run session maintenance for its child contexts.
        manager = config.find('./web-container/session-config/session-manager/manager-properties')
        if manager is not None:
            manager.set('reap-interval-in-seconds', '0')
        # Public health checks use the HR WSDL; Swagger is served by Worker.
        for tag in ('microprofile-healthcheck-configuration', 'microprofile-metrics-configuration',
                    'microprofile-openapi-configuration'):
            endpoint = config.find(tag)
            if endpoint is not None:
                endpoint.set('enabled', 'false')
        for listener in config.findall('./iiop-service/iiop-listener'):
            listener.set('address', '127.0.0.1')
        # Payara maps a JMS host named "localhost" to 0.0.0.0 on its lazy proxy.
        jms = config.find('jms-service')
        if jms is None:
            jms = ET.SubElement(config, 'jms-service', {'type': 'EMBEDDED', 'default-jms-host': 'default_JMS_host'})
        jms_hosts = jms.findall('jms-host')
        if not jms_hosts:
            jms_hosts = [ET.SubElement(jms, 'jms-host', {'name': 'default_JMS_host', 'port': '${JMS_PROVIDER_PORT}'})]
        for host in jms_hosts:
            host.set('host', '127.0.0.1')
    for listener in config.findall('./network-config/network-listeners/network-listener'):
        listener.set('address', '127.0.0.1')
        if listener.get('name') == 'http-listener-1':
            listener.set('enabled', 'false')
    config.find("./network-config/protocols/protocol[@name='http-listener-2']/ssl").set('cert-nickname', lab)
    pool = config.find('ejb-container')
    if pool is None:
        pool = ET.SubElement(config, 'ejb-container')
    for key, variable, default in [('steady-pool-size', 'EJB_POOL_MIN', '2'), ('max-pool-size', 'EJB_POOL_MAX', '32'),
                                   ('pool-resize-quantity', 'EJB_POOL_RESIZE', '2'), ('pool-idle-timeout-in-seconds', 'EJB_POOL_IDLE', '60')]:
        pool.set(key, os.environ.get(variable, default))
    for name, value in [('thread-core-pool-size', '0'), ('thread-max-pool-size', '4'), ('prestart-all-core-threads', 'false'), ('allow-core-thread-timeout', 'true')]:
        prop = pool.find("property[@name='" + name + "']")
        if prop is None:
            prop = ET.SubElement(pool, 'property', {'name': name})
        prop.set('value', value)
    das = config.find('./admin-service/das-config')
    if das is not None:
        das.set('autodeploy-enabled', 'false')
        das.set('dynamic-reload-enabled', 'false')
    monitoring = config.find('monitoring-service')
    if monitoring is None:
        monitoring = ET.SubElement(config, 'monitoring-service')
    levels = monitoring.find('module-monitoring-levels')
    if levels is None:
        levels = ET.SubElement(monitoring, 'module-monitoring-levels')
    levels.set('ejb-container', 'HIGH')
    java = config.find('java-config')
    java.set('java-home', os.environ['JAVA_HOME'])
    for option in list(java.findall('jvm-options')):
        if option.text.startswith(('-Xmx', '-Xms', '-XX:MaxMetaspaceSize', '-XX:ActiveProcessorCount', '-Xss', '-Xint', '-XX:UseSerialGC', '-XX:+UseSerialGC', '-XX:CompressedClassSpaceSize', '-XX:ReservedCodeCacheSize', '-XX:TieredStopAtLevel', '-XX:CICompilerCount', '-XX:-UseNotificationThread', '-Dorg.apache.felix.eventadmin.ThreadPoolSize')):
            java.remove(option)
    compilation = ['-XX:TieredStopAtLevel=1', '-XX:CICompilerCount=1'] if lab == 'soa-lab4' else ['-Xint']
    for value in ['-Xms32m', '-Xmx256m', '-Xss512k', '-XX:+UseSerialGC', '-XX:MaxMetaspaceSize=160m', '-XX:CompressedClassSpaceSize=16m', '-XX:ReservedCodeCacheSize=32m', '-XX:ActiveProcessorCount=1', *compilation, '-XX:-UseNotificationThread', '-Dorg.apache.felix.eventadmin.ThreadPoolSize=2']:
        ET.SubElement(java, 'jvm-options').text = value
    for pool in config.findall('./thread-pools/thread-pool'):
        pool.set('min-thread-pool-size', '1')
        pool.set('max-thread-pool-size', '4')
        if lab == 'soa-lab4' and pool.get('name') == 'http-thread-pool':
            pool.set('max-thread-pool-size', '2')
    tree.write(path, encoding='UTF-8', xml_declaration=True)

health = ('GET', '/soap/hr?wsdl', 200) if lab == 'soa-lab4' else ('OPTIONS', '/hr/fire/1', 204)
(home / 'haproxy.cfg').write_text(f'''global
    log stdout format raw local0
    nbthread 1
    maxconn 256
    stats socket {home}/run/haproxy.sock mode 600 level admin
    ssl-default-bind-options ssl-min-ver TLSv1.2

defaults
    log global
    option httplog
    mode http
    timeout connect 5s
    timeout client 30s
    timeout server 30s

frontend hr
    bind 127.0.0.1:{os.environ['HR_PROXY_PORT']} ssl crt {home}/tls/server.pem
    capture request header X-HR-Trace len 36
    capture request header SOAPAction len 64
    default_backend hr_nodes

backend hr_nodes
    balance roundrobin
    option httpchk
    http-check send meth {health[0]} uri {health[1]} ver HTTP/1.1 hdr Host localhost
    http-check expect status {health[2]}
    server hr-1 127.0.0.1:{port_base + port_step + 81} ssl verify required ca-file {home}/tls/server.crt verifyhost localhost check inter 2s fall 2 rise 2
    server hr-2 127.0.0.1:{port_base + 2*port_step + 81} ssl verify required ca-file {home}/tls/server.crt verifyhost localhost check inter 2s fall 2 rise 2
''')
