package lab.mule;

import java.io.ByteArrayInputStream;
import javax.xml.bind.JAXBContext;
import javax.xml.bind.JAXBException;
import javax.xml.parsers.DocumentBuilderFactory;
import lab.mule.soap.FaultDetail;
import lab.mule.soap.GetFireLocationResponse;
import lab.mule.soap.MoveWorkerResponse;
import lab.mule.soap.ObjectFactory;
import org.mule.api.MuleEventContext;
import org.mule.api.MuleMessage;
import org.mule.api.lifecycle.Callable;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class ReadSoapResponse implements Callable {
  static final String SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
  private static final String HR = "urn:soa:hr:v1";
  static final JAXBContext MODEL;
  static {
    try {
      MODEL = JAXBContext.newInstance(ObjectFactory.class);
    } catch (JAXBException e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  public Object onCall(MuleEventContext context) throws Exception {
    MuleMessage message = context.getMessage();
    String node = message.getInboundProperty("x-hr-node");
    if (node != null) message.setOutboundProperty("X-HR-Node", node);
    message.setOutboundProperty("X-HR-Trace", message.getInvocationProperty("trace"));
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    Element envelope = factory.newDocumentBuilder()
        .parse(new ByteArrayInputStream(message.getPayloadAsBytes())).getDocumentElement();
    if (!SOAP.equals(envelope.getNamespaceURI()) || !"Envelope".equals(envelope.getLocalName()))
      throw new IllegalArgumentException("Expected SOAP 1.1 envelope");
    Element body = child(envelope, SOAP, "Body");
    if (body.getElementsByTagNameNS(SOAP, "Fault").getLength() > 0) {
      Element fault = child(child(child(body, SOAP, "Fault"), null, "detail"), HR, "HrFault");
      FaultDetail detail = MODEL.createUnmarshaller().unmarshal(fault, FaultDetail.class).getValue();
      return RestResponse.error(message, detail.getStatus(), detail.getMessage(), detail.getViolations());
    }
    if ("getFireLocation".equals(message.getInvocationProperty("operation"))) {
      GetFireLocationResponse response = MODEL.createUnmarshaller()
          .unmarshal(child(body, HR, "getFireLocationResponse"), GetFireLocationResponse.class).getValue();
      message.setOutboundProperty("Location", response.getLocation());
      return RestResponse.write(message, 307, null);
    }
    MoveWorkerResponse result = MODEL.createUnmarshaller()
        .unmarshal(child(body, HR, "moveWorkerResponse"), MoveWorkerResponse.class).getValue();
    return RestResponse.write(message, 200, result);
  }

  private static Element child(Element parent, String namespace, String name) {
    for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element && java.util.Objects.equals(namespace, n.getNamespaceURI())
          && name.equals(n.getLocalName())) return (Element) n;
    throw new IllegalArgumentException("Missing " + name + " in HR SOAP response");
  }
}
