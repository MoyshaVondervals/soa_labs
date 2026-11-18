package lab.worker.config;

import org.springframework.stereotype.Component;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.beans.factory.annotation.Autowired;
import javax.transaction.Transactional;
import java.util.Map;
import lab.worker.repository.OrganizationRepository;

@Component
public class OrganizationSeeder {
  private static final Map<Long, String> ORGANIZATIONS =
      Map.of(10L, "Организация 10", 20L, "Организация 20", 30L, "Организация 30");

  @Autowired private OrganizationRepository organizations;

  @Transactional
  @EventListener(ApplicationReadyEvent.class)
  public void seed() {
    ORGANIZATIONS.forEach(organizations::createIfAbsent);
  }
}//razobrats9l//razobrats9l//razobrats9l//razobrats9l
