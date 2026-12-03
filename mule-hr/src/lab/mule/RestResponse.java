package lab.mule;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.datatype.XMLGregorianCalendar;
import org.mule.api.MuleMessage;

final class RestResponse {
  private static final ObjectMapper JSON = new ObjectMapper().registerModule(new SimpleModule()
      .addSerializer(XMLGregorianCalendar.class, ToStringSerializer.instance));

  static byte[] write(MuleMessage message, int status, Object body) throws JsonProcessingException {
    message.setOutboundProperty("http.status", status);
    message.setOutboundProperty("Cache-Control", "no-store");
    String origin = message.getInvocationProperty("restOrigin");
    if (origin != null && origin.equals(System.getenv("APP_CORS_ORIGIN"))) {
      message.setOutboundProperty("Access-Control-Allow-Origin", origin);
      message.setOutboundProperty("Access-Control-Allow-Methods", "POST, PATCH, OPTIONS");
      message.setOutboundProperty("Access-Control-Allow-Headers", "Accept, Content-Type");
      message.setOutboundProperty("Access-Control-Expose-Headers", "Location");
      message.setOutboundProperty("Vary", "Origin");
    }
    message.setOutboundProperty("Content-Type", "application/json; charset=utf-8");
    if (body == null) return new byte[0];
    return JSON.writeValueAsBytes(body);
  }

  static byte[] error(MuleMessage message, int status, String description, List<?> violations)
      throws JsonProcessingException {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("timestamp", Instant.now().toString());
    body.put("status", status);
    body.put("error", org.apache.commons.httpclient.HttpStatus.getStatusText(status));
    body.put("message", description);
    body.put("path", message.getInvocationProperty("restPath"));
    if (violations != null && !violations.isEmpty()) body.put("violations", violations);
    return write(message, status, body);
  }
}
