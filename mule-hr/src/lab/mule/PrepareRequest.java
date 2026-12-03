package lab.mule;

import java.io.StringWriter;
import java.text.ParseException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.bind.Marshaller;
import javax.ws.rs.core.MediaType;
import lab.mule.soap.GetFireLocation;
import lab.mule.soap.MoveWorker;
import org.mule.api.MuleEventContext;
import org.mule.api.MuleMessage;
import org.mule.api.lifecycle.Callable;
import org.mule.transport.NullPayload;
import org.glassfish.jersey.message.internal.HttpHeaderReader;

public class PrepareRequest implements Callable {
  private static final Pattern FIRE = Pattern.compile("/hr/fire/([^/]+)/?");
  private static final Pattern MOVE = Pattern.compile("/hr/move/([^/]+)/([^/]+)/([^/]+)/?");

  public Object onCall(MuleEventContext context) throws Exception {
    MuleMessage message = context.getMessage();
    String path = message.getInboundProperty("http.request.path");
    String method = message.getInboundProperty("http.method");
    message.setInvocationProperty("restPath", path);
    message.setInvocationProperty("restOrigin", message.getInboundProperty("origin"));
    if ("OPTIONS".equals(method)) return RestResponse.write(message, 204, null);
    if (("POST".equals(method) || "PATCH".equals(method) || "PUT".equals(method))
        && !(message.getPayload() instanceof NullPayload) && message.getPayloadAsBytes().length != 0)
      return RestResponse.error(message, 415,
          "Data must be supplied through URL parameters; request bodies are unsupported", null);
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
    } else if (fire.matches() || move.matches()) {
      return RestResponse.error(message, 405, "HTTP 405 Method Not Allowed", null);
    } else {
      return RestResponse.error(message, 404, "HTTP 404 Not Found", null);
    }
    String accept = message.getInboundProperty("accept");
    if (accept != null) {
      try {
        if (HttpHeaderReader.readAcceptMediaType(accept).stream().noneMatch(
            type -> type.getQuality() > 0 && type.isCompatible(MediaType.APPLICATION_JSON_TYPE)))
          return RestResponse.error(message, 406, "HTTP 406 Not Acceptable", null);
      } catch (ParseException e) {
        return RestResponse.error(message, 400, "Invalid Accept header", null);
      }
    }
    message.setInvocationProperty("operation", operation);
    message.setInvocationProperty("soapAction", "\"urn:soa:hr:v1/" + operation + "\"");
    message.setInvocationProperty("trace", UUID.randomUUID().toString());
    StringWriter body = new StringWriter();
    Marshaller xml = ReadSoapResponse.MODEL.createMarshaller();
    xml.setProperty(Marshaller.JAXB_FRAGMENT, true);
    xml.marshal(request, body);
    return "<s:Envelope xmlns:s=\"" + ReadSoapResponse.SOAP + "\"><s:Body>" + body
        + "</s:Body></s:Envelope>";
  }
}
