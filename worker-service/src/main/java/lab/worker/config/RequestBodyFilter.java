package lab.worker.config;

import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerRequestFilter;
import javax.ws.rs.container.PreMatching;
import javax.ws.rs.ext.Provider;
import java.io.IOException;
import java.util.Set;
import lab.worker.exception.ApiException;

@Provider
@PreMatching
public class RequestBodyFilter implements ContainerRequestFilter {
  private static final Set<String> METHODS_WITH_BODY = Set.of("POST", "PUT", "PATCH");

  @Override
  public void filter(ContainerRequestContext request) throws IOException {
    if (METHODS_WITH_BODY.contains(request.getMethod()) && request.getEntityStream().read() != -1)
      throw new ApiException(
          415, "Data must be supplied through URL parameters; request bodies are unsupported");
  }
}
