FROM eclipse-temurin:17-jdk
COPY --from=dist payara.zip /tmp/payara.zip
RUN cd /opt && jar xf /tmp/payara.zip && chmod +x payara6/bin/* payara6/glassfish/bin/* && rm /tmp/payara.zip
COPY entrypoint.sh /opt/entrypoint.sh
CMD ["bash", "/opt/entrypoint.sh"]
