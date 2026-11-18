package lab.worker.exception;

import javax.ws.rs.core.Context;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.UriInfo;
import javax.ws.rs.ext.ExceptionMapper;
import javax.ws.rs.ext.Provider;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

@Provider
public class UnexpectedExceptionMapper implements ExceptionMapper<Throwable> {
  private static final Logger LOG = Logger.getLogger(UnexpectedExceptionMapper.class.getName());

  @Context private UriInfo uri;

  @Override
  public Response toResponse(Throwable e) {
    LOG.log(Level.SEVERE, "Unhandled request error", e);
    return ErrorResponses.of(500, "Internal service error", List.of(), uri);
  }
}
