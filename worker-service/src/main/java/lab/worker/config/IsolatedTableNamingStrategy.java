package lab.worker.config;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;

public class IsolatedTableNamingStrategy extends PhysicalNamingStrategyStandardImpl {
  private final String tablePrefix = System.getenv().getOrDefault("WORKER_TABLE_PREFIX", "lab3_");

  @Override
  public Identifier toPhysicalTableName(Identifier name, JdbcEnvironment environment) {
    return Identifier.toIdentifier(tablePrefix + name.getText(), name.isQuoted());
  }
}
