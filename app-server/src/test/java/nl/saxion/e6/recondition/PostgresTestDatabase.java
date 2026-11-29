package nl.saxion.e6.recondition;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import org.postgresql.ds.PGSimpleDataSource;

/** An isolated database for migrations that explicitly target the public schema. */
public final class PostgresTestDatabase implements AutoCloseable {
  private final PGSimpleDataSource admin;
  private final String name;
  private final PGSimpleDataSource source;

  public PostgresTestDatabase(String url) throws SQLException {
    admin = source(url);
    name = "test_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection connection = admin.getConnection(); var statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + name);
    }
    source = source(url);
    source.setDatabaseName(name);
  }

  public PGSimpleDataSource source() {
    return source;
  }

  public void clearSeedData() throws SQLException {
    try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
      statement.execute("TRUNCATE device_family, app_user, organization, rule, config_section_definition RESTART IDENTITY CASCADE");
    }
  }

  private static PGSimpleDataSource source(String url) {
    var source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    return source;
  }

  @Override
  public void close() throws SQLException {
    try (Connection connection = admin.getConnection(); var statement = connection.createStatement()) {
      statement.execute("DROP DATABASE " + name);
    }
  }
}