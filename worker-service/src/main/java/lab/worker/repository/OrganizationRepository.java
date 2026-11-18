package lab.worker.repository;

import org.springframework.stereotype.Component;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.util.Optional;
import lab.worker.model.Organization;

@Component
public class OrganizationRepository {
  @PersistenceContext private EntityManager em;

  public Optional<Organization> findById(long id) {
    return Optional.ofNullable(em.find(Organization.class, id));
  }

  public void createIfAbsent(long id, String name) {
    em.createNativeQuery("insert into " + tableName() + " (id, name) values (:id, :name) on conflict (id) do nothing")
        .setParameter("id", id)
        .setParameter("name", name)
        .executeUpdate();
  }
  private String tableName() {
    var factory = em.getEntityManagerFactory().unwrap(org.hibernate.engine.spi.SessionFactoryImplementor.class);
    var entity = (org.hibernate.persister.entity.AbstractEntityPersister)
        factory.getMetamodel().entityPersister(Organization.class);
    return entity.getTableName();
  }
}

//razobrats9l