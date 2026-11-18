package lab.worker.exception;

import javax.ws.rs.core.Context;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.UriInfo;
import javax.ws.rs.ext.ExceptionMapper;
import javax.ws.rs.ext.Provider;

@Provider
public class ApiExceptionMapper implements ExceptionMapper<ApiException> {
  @Context private UriInfo uri;

  @Override
  public Response toResponse(ApiException e) {
    return ErrorResponses.of(e.getStatus(), e.getMessage(), e.getViolations(), uri);
  }
}
