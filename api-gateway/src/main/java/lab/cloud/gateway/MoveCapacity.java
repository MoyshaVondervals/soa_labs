package lab.cloud.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.netflix.zuul.ZuulFilter;
import com.netflix.zuul.context.RequestContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MoveCapacity {
  private static final String ACQUIRED = MoveCapacity.class.getName();

  @Bean
  public ZuulFilter acquireMoveCapacity(
      @Value("${app.hr.max-concurrent-moves:0}") int limit, ObjectMapper mapper) {
    Semaphore capacity = new Semaphore(Math.max(limit, 1));
    return new ZuulFilter() {
      public String filterType() { return "pre"; }
      public int filterOrder() { return 0; }
      public boolean shouldFilter() {
        return limit > 0 && RequestContext.getCurrentContext().getRequest().getRequestURI().startsWith("/hr/move/");
      }
      public Object run() {
        RequestContext context = RequestContext.getCurrentContext();
        if (capacity.tryAcquire()) {
          context.set(ACQUIRED, capacity);
        } else {
          context.setSendZuulResponse(false);
          context.setResponseStatusCode(503);
          context.addZuulResponseHeader("Content-Type", "application/json");
          context.addZuulResponseHeader("Retry-After", "1");
          try {
            context.setResponseBody(mapper.writeValueAsString(Map.of(
                "timestamp", OffsetDateTime.now(ZoneOffset.UTC).toString(),
                "status", 503,
                "error", "Service Unavailable",
                "message", "HR capacity is exhausted; check current organization before retrying",
                "path", context.getRequest().getRequestURI())));
          } catch (Exception error) {
            throw new IllegalStateException(error);
          }
        }
        return null;
      }
    };
  }

  @Bean
  public ZuulFilter releaseMoveCapacity() { return release("post"); }

  @Bean
  public ZuulFilter releaseFailedMoveCapacity() { return release("error"); }

  private static ZuulFilter release(String type) {
    return new ZuulFilter() {
      public String filterType() { return type; }
      public int filterOrder() { return -1; }
      public boolean shouldFilter() { return RequestContext.getCurrentContext().containsKey(ACQUIRED); }
      public Object run() {
        Semaphore capacity = (Semaphore) RequestContext.getCurrentContext().remove(ACQUIRED);
        if (capacity != null) capacity.release();
        return null;
      }
    };
  }
}
