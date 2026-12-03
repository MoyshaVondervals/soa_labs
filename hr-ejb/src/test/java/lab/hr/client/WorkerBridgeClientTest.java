package lab.hr.client;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import lab.hr.dto.OrganizationAssignment;
import lab.hr.dto.Violation;
import lab.hr.exception.ApiException;
import org.junit.jupiter.api.Test;

class WorkerBridgeClientTest {
  @Test
  void postsOncePerCallAndDecodesTypedSuccessAndFault() throws Exception {
    var count = new AtomicInteger();
    var action = new AtomicReference<String>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/internal/worker-bridge", exchange -> {
      action.set(exchange.getRequestHeaders().getFirst("SOAPAction"));
      exchange.getRequestBody().readAllBytes();
      boolean first = count.incrementAndGet() == 1;
      String body = first ? """
          <b:assignOrganizationResponse><b:worker>
            <h:id>42</h:id><h:name>A &amp; B</h:name><h:coordinates><h:x>1</h:x><h:y>2</h:y></h:coordinates>
            <h:creationDate>2026-01-01T12:30:00.123+03:00</h:creationDate><h:salary>100.25</h:salary>
            <h:position>BAKER</h:position><h:status>HIRED</h:status>
            <h:person><h:passportID>ABC</h:passportID><h:eyeColor>WHITE</h:eyeColor><h:hairColor>RED</h:hairColor></h:person>
          </b:worker><b:organizationId>20</b:organizationId></b:assignOrganizationResponse>
          """ : """
          <s:Fault><faultcode>s:Client</faultcode><faultstring>Invalid</faultstring><detail>
            <b:WorkerBridgeFault><h:status>422</h:status><h:message>Invalid</h:message>
              <h:violations><h:field>organizationId</h:field><h:message>Invalid id</h:message></h:violations>
            </b:WorkerBridgeFault></detail></s:Fault>
          """;
      byte[] response = ("""
          <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:b="urn:soa:worker-bridge:v1"
             xmlns:h="urn:soa:hr:v1"><s:Body>
          """ + body + "</s:Body></s:Envelope>").getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "text/xml; charset=UTF-8");
      exchange.sendResponseHeaders(first ? 200 : 500, response.length);
      try (exchange) { exchange.getResponseBody().write(response); }
    });
    server.start();
    try {
      String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/internal/worker-bridge";
      var client = new WorkerBridgeClient(endpoint, null);
      var assignment = new OrganizationAssignment(10L, 20L);
      var result = client.assign(42, assignment);
      assertEquals(20L, result.organizationId());
      assertEquals("A & B", result.worker().getName());
      assertEquals("ABC", result.worker().getPerson().getPassportID());
      assertEquals("2026-01-01T12:30:00.123+03:00", result.worker().getCreationDate().toString());
      assertNull(result.worker().getEndDate());
      assertEquals("\"urn:soa:worker-bridge:v1/assignOrganization\"", action.get());
      var fault = assertThrows(ApiException.class, () -> client.assign(42, assignment));
      assertEquals(422, fault.getStatus());
      assertEquals(new Violation("organizationId", "Invalid id"), fault.getViolations().get(0));
      assertEquals(2, count.get());
    } finally {
      server.stop(0);
    }
  }
}
