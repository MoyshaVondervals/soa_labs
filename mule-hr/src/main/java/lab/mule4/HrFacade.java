package lab.mule4;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.ws.rs.core.MediaType;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.text.ParseException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.datatype.XMLGregorianCalendar;
import javax.xml.parsers.DocumentBuilderFactory;
import lab.mule4.soap.FaultDetail;
import lab.mule4.soap.GetFireLocation;
import lab.mule4.soap.GetFireLocationResponse;
import lab.mule4.soap.MoveWorker;
import lab.mule4.soap.MoveWorkerResponse;
import lab.mule4.soap.ObjectFactory;
import org.glassfish.jersey.message.internal.HttpHeaderReader;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Transport adapter called by Mule 4. The HR EJB owns validation and business decisions. */
public final class HrFacade {
  private static final String SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
  private static final String HR = "urn:soa:hr:v1";
  private static final Pattern FIRE = Pattern.compile("/hr/fire/([^/]+)/?");
  private static final Pattern MOVE = Pattern.compile("/hr/move/([^/]+)/([^/]+)/([^/]+)/?");
  private static final ObjectMapper JSON = new ObjectMapper().registerModule(new SimpleModule()
      .addSerializer(XMLGregorianCalendar.class, ToStringSerializer.instance));
  private static final JAXBContext MODEL;

  static {
    try {
      MODEL = JAXBContext.newInstance(ObjectFactory.class);
    } catch (JAXBException e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  private HrFacade() {}

  public static Map<String, Object> prepare(String method, String path, String accept,
                                             String origin, boolean hasBody) throws Exception {
    if ("OPTIONS".equals(method)) return response(204, origin, null, Map.of());
    if (hasBody && ("PATCH".equals(method) || "POST".equals(method) || "PUT".equals(method)))
      return error(415, path, origin, "Data must be supplied through URL parameters; request bodies are unsupported",
          List.of(), Map.of());

    Matcher fire = FIRE.matcher(path);
    Matcher move = MOVE.matcher(path);
    String operation;
    Object request;
    if (fire.matches() && "PATCH".equals(method)) {
      operation = "getFireLocation";
      GetFireLocation args = new GetFireLocation();
      args.setId(fire.group(1));
      request = args;
    } else if (move.matches() && "POST".equals(method)) {
      operation = "moveWorker";
      MoveWorker args = new MoveWorker();
      args.setWorkerId(move.group(1));
      args.setIdFrom(move.group(2));
      args.setIdTo(move.group(3));
      request = args;
    } else {
      int status = fire.matches() || move.matches() ? 405 : 404;
      return error(status, path, origin, "HTTP " + status + " " + reason(status), List.of(), Map.of());
    }
    if (!accept.isEmpty()) {
      try {
        if (HttpHeaderReader.readAcceptMediaType(accept).stream().noneMatch(
            t -> t.getQuality() > 0 && t.isCompatible(MediaType.APPLICATION_JSON_TYPE)))
          return error(406, path, origin, "HTTP 406 Not Acceptable", List.of(), Map.of());
      } catch (ParseException e) {
        return error(400, path, origin, "Invalid Accept header", List.of(), Map.of());
      }
    }
    Marshaller xml = MODEL.createMarshaller();
    xml.setProperty(Marshaller.JAXB_FRAGMENT, true);
    StringWriter body = new StringWriter();
    xml.marshal(request, body);
    return Map.of("operation", operation, "trace", UUID.randomUUID().toString(),
        "soapAction", "\"" + HR + "/" + operation + "\"",
        "body", "<s:Envelope xmlns:s=\"" + SOAP + "\"><s:Body>" + body + "</s:Body></s:Envelope>");
  }

  public static Map<String, Object> decode(byte[] bytes, String operation, String node,
                                            String trace, String path, String origin) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    Element envelope = factory.newDocumentBuilder()
        .parse(new ByteArrayInputStream(bytes)).getDocumentElement();
    if (!SOAP.equals(envelope.getNamespaceURI()) || !"Envelope".equals(envelope.getLocalName()))
      throw new IllegalArgumentException("Expected SOAP 1.1 envelope");
    Element body = child(envelope, SOAP, "Body");
    Map<String, String> headers = new LinkedHashMap<>();
    headers.put("X-HR-Trace", trace);
    if (!node.isEmpty()) headers.put("X-HR-Node", node);
    if (body.getElementsByTagNameNS(SOAP, "Fault").getLength() > 0) {
      Element fault = child(child(child(body, SOAP, "Fault"), null, "detail"), HR, "HrFault");
      FaultDetail detail = MODEL.createUnmarshaller().unmarshal(fault, FaultDetail.class).getValue();
      return error(detail.getStatus(), path, origin, detail.getMessage(), detail.getViolations(), headers);
    }
    if ("getFireLocation".equals(operation)) {
      GetFireLocationResponse result = MODEL.createUnmarshaller()
          .unmarshal(child(body, HR, "getFireLocationResponse"), GetFireLocationResponse.class).getValue();
      headers.put("Location", Objects.requireNonNull(result.getLocation()));
      return response(307, origin, null, headers);
    }
    MoveWorkerResponse result = MODEL.createUnmarshaller()
        .unmarshal(child(body, HR, "moveWorkerResponse"), MoveWorkerResponse.class).getValue();
    return response(200, origin, result, headers);
  }

  public static Map<String, Object> transportError(int status, String path, String origin) throws Exception {
    return error(status, path, origin, "HR SOAP request failed; check current organization before retrying",
        List.of(), Map.of());
  }

  private static Element child(Element parent, String namespace, String name) {
    for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof Element element && Objects.equals(namespace, n.getNamespaceURI())
          && name.equals(n.getLocalName())) return element;
    }
    throw new IllegalArgumentException("Missing " + name + " in HR SOAP response");
  }

  private static String reason(int status) {
    var known = jakarta.ws.rs.core.Response.Status.fromStatusCode(status);
    return known == null ? "HTTP error" : known.getReasonPhrase();
  }

  private static Map<String, Object> error(int status, String path, String origin, String message,
                                            List<?> violations, Map<String, String> headers) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("timestamp", Instant.now().toString());
    body.put("status", status);
    body.put("error", status == 422 ? "Unprocessable Entity" : reason(status));
    body.put("message", message);
    body.put("path", path);
    if (!violations.isEmpty()) body.put("violations", violations);
    return response(status, origin, body, headers);
  }

  private static Map<String, Object> response(int status, String origin, Object body,
                                               Map<String, String> extraHeaders) throws Exception {
    Map<String, String> headers = new LinkedHashMap<>(extraHeaders);
    headers.put("Cache-Control", "no-store");
    headers.put("Content-Type", "application/json; charset=utf-8");
    if (!origin.isEmpty() && origin.equals(System.getenv("APP_CORS_ORIGIN"))) {
      headers.put("Access-Control-Allow-Origin", origin);
      headers.put("Access-Control-Allow-Methods", "POST, PATCH, OPTIONS");
      headers.put("Access-Control-Allow-Headers", "Accept, Content-Type");
      headers.put("Access-Control-Expose-Headers", "Location");
      headers.put("Vary", "Origin");
    }
    return Map.of("status", status, "headers", headers, "body", body == null ? new byte[0] : JSON.writeValueAsBytes(body));
  }
}
