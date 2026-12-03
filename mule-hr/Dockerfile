FROM eclipse-temurin:8-jdk
ENV MULE_HOME=/opt/mule
COPY --from=dist mule-runtime.tar.gz /tmp/mule.tar.gz
RUN echo '36288d672c8ced3326e62b0aaad03e46be2a9352ed5d7bd91b3d84d6c799d807  /tmp/mule.tar.gz' | sha256sum -c - \
 && mkdir /opt/mule && tar xzf /tmp/mule.tar.gz -C /opt/mule --strip-components=1 && rm /tmp/mule.tar.gz \
 && sed -i -e 's/^wrapper.java.initmemory=.*/wrapper.java.initmemory=64/' \
    -e 's/^wrapper.java.maxmemory=.*/wrapper.java.maxmemory=256/' \
    -e '/^wrapper.java.additional.1[23]=/s/512m/32m/' /opt/mule/conf/wrapper.conf
WORKDIR /opt/mule/apps/hr
COPY --from=contract hr-v1.xsd /tmp/hr-v1.xsd
# The runtime uses JAXB 2 on Java 8. Only the compiler customization namespace differs.
RUN sed -i -e 's|https://jakarta.ee/xml/ns/jaxb|http://java.sun.com/xml/ns/jaxb|' \
    -e 's/jaxb:version="3.0"/jaxb:version="2.1"/' /tmp/hr-v1.xsd \
 && mkdir -p /tmp/src classes && xjc -quiet -p lab.mule.soap -d /tmp/src /tmp/hr-v1.xsd
COPY src/lab/ /tmp/src/lab/
RUN find /tmp/src -name '*.java' > /tmp/sources \
 && javac -encoding UTF-8 -cp '/opt/mule/lib/mule/*:/opt/mule/lib/opt/*' -d classes @/tmp/sources
COPY mule-config.xml ./
WORKDIR /opt/mule
RUN printf 'enabledProtocols=TLSv1.2\nenabledCipherSuites=TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256\n' > conf/tls-default.conf
CMD ["bin/mule", "console"]
