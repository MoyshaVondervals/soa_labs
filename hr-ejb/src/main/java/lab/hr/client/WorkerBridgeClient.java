package lab.hr.client;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.xml.ws.BindingProvider;
import jakarta.xml.ws.WebServiceException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Set;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import lab.hr.api.model.WorkerDto;
import lab.hr.bridge.v1.AssignOrganization;
import lab.hr.bridge.v1.BridgeFault;
import lab.hr.bridge.v1.WorkerBridgeService;
import lab.hr.config.JsonMapperFactory;
import lab.hr.dto.OrganizationAssignment;
import lab.hr.dto.Violation;
import lab.hr.dto.WorkerOrganizationDto;
import lab.hr.exception.ApiException;

final class WorkerBridgeClient {
  private static final Set<Integer> FAULT_STATUSES = Set.of(400, 409, 410, 422, 502, 503, 504);
  private static final ObjectMapper XML_MODEL = JsonMapperFactory.MAPPER.copy()
      .disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
      .registerModule(new SimpleModule().addSerializer(XMLGregorianCalendar.class, ToStringSerializer.instance));
  private final WorkerBridgeService service = new WorkerBridgeService();
  private final String url;
  private final SSLSocketFactory sockets;

  WorkerBridgeClient(String url, KeyStore trust) {
    this.url = url;
    if (trust == null) {
      sockets = null;
      return;
    }
    try {
      var managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
      managers.init(trust);
      var context = SSLContext.getInstance("TLS");
      context.init(null, managers.getTrustManagers(), null);
      sockets = context.getSocketFactory();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Cannot initialize Worker bridge TLS", e);
    }
  }

  WorkerOrganizationDto assign(long workerId, OrganizationAssignment assignment) {
    // JAX-WS ports carry mutable request contexts; each concurrent EJB call gets its own.
    var port = service.getWorkerBridgePort();
    var context = ((BindingProvider) port).getRequestContext();
    context.put(BindingProvider.ENDPOINT_ADDRESS_PROPERTY, url);
    context.put("com.sun.xml.ws.connect.timeout", 5000);
    context.put("com.sun.xml.ws.request.timeout", 15000);
    context.put("com.sun.xml.ws.transport.http.client.streaming.chunk.size", 8192);
    if (sockets != null) context.put("com.sun.xml.ws.transport.https.client.SSLSocketFactory", sockets);

    var request = new AssignOrganization();
    request.setWorkerId(workerId);
    request.setExpectedOrganizationId(assignment.expectedOrganizationId());
    request.setOrganizationId(assignment.organizationId());
    try {
      var response = port.assignOrganization(request);
      return new WorkerOrganizationDto(
          XML_MODEL.convertValue(response.getWorker(), WorkerDto.class), response.getOrganizationId());
    } catch (BridgeFault e) {
      var fault = e.getFaultInfo();
      if (fault == null || !FAULT_STATUSES.contains(fault.getStatus()))
        throw ApiException.badGateway("Worker bridge returned an invalid fault");
      throw new ApiException(fault.getStatus(), fault.getMessage(),
          fault.getViolations().stream().map(v -> new Violation(v.getField(), v.getMessage())).toList());
    } catch (WebServiceException e) {
      for (Throwable cause = e; cause != null; cause = cause.getCause()) {
        if (cause instanceof SocketTimeoutException)
          throw new ApiException(504, "Worker bridge request timed out; check current organization before retrying");
        if (cause instanceof SSLException) throw ApiException.badGateway("Worker bridge TLS validation failed");
        if (cause instanceof ConnectException || cause instanceof UnknownHostException)
          throw new ApiException(503, "Worker bridge is unavailable");
      }
      throw ApiException.badGateway("Worker bridge returned an invalid SOAP response");
    } catch (IllegalArgumentException e) {
      throw ApiException.badGateway("Worker bridge returned an invalid worker");
    } finally {
      if (port instanceof java.io.Closeable proxy) {
        try {
          proxy.close();
        } catch (java.io.IOException ignored) {
          // Closing the transport cannot change the outcome of the assignment.
        }
      }
    }
  }
}
