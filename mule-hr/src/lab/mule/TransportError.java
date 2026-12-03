package lab.mule;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;
import org.mule.api.MuleEventContext;
import org.mule.api.MuleMessage;
import org.mule.api.lifecycle.Callable;

public class TransportError implements Callable {
  public Object onCall(MuleEventContext context) throws Exception {
    MuleMessage message = context.getMessage();
    int status = 502;
    for (Throwable cause = message.getExceptionPayload().getException(); cause != null; cause = cause.getCause()) {
      if (cause instanceof TimeoutException || cause instanceof SocketTimeoutException) status = 504;
      if (cause instanceof ConnectException || cause instanceof UnknownHostException) status = 503;
    }
    return RestResponse.error(message, status, "HR SOAP request failed; check current organization before retrying", null);
  }
}
