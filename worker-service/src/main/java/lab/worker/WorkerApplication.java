package lab.worker;

import javax.ws.rs.ApplicationPath;
import org.glassfish.jersey.server.ResourceConfig;
import org.springframework.context.annotation.Configuration;
import lab.worker.api.OpenApiDefinition;
import lab.worker.config.CorsFilter;
import lab.worker.config.JsonWriter;
import lab.worker.config.RequestBodyFilter;
import lab.worker.controller.WorkerController;
import lab.worker.exception.ApiExceptionMapper;
import lab.worker.exception.UnexpectedExceptionMapper;
import lab.worker.exception.WebApplicationExceptionMapper;

@ApplicationPath("/api")
@Configuration
public class WorkerApplication extends ResourceConfig implements OpenApiDefinition {
  public WorkerApplication() {
    registerClasses(
        WorkerController.class,
        JsonWriter.class,
        CorsFilter.class,
        RequestBodyFilter.class,
        ApiExceptionMapper.class,
        WebApplicationExceptionMapper.class,
        UnexpectedExceptionMapper.class);
  }
}
