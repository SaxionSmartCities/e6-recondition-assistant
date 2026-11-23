package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Persistence;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BaselineSchemaTest {
  @Test
  void baselineMatchesHibernateMetadata(@TempDir Path tempDir) throws Exception {
    Path output = tempDir.resolve("schema.sql");
    Persistence.generateSchema(
        "migration-metadata",
        Map.of(
            "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
            "hibernate.boot.allow_jdbc_metadata_access", "false",
            "jakarta.persistence.schema-generation.scripts.action", "create",
            "jakarta.persistence.schema-generation.scripts.create-target", output.toString(),
            "hibernate.hbm2ddl.schema-generation.script.append", "false"));
    String generated = Files.readString(output).replace("\r\n", "\n").trim();
    String table =
        generated.lines()
            .filter(line -> line.startsWith("create table configuration_set "))
            .findFirst()
            .orElseThrow();
    assertTrue(table.contains(", record_version bigint not null"));
    String expected =
        generated
            .replace(table, table.replace(", record_version bigint not null", ""))
            .replace("organization_id bigint not null, primary key (id), constraint unique_issuer_subject",
                "organization_id bigint, primary key (id), constraint unique_issuer_subject")
            .replace("email varchar(255) not null,", "email varchar(255) not null unique,")
            .replace(", constraint unique_issuer_email unique (issuer, email)", "")
            .replace("managed_id varchar(255) not null unique", "managed_id varchar(255) not null");
    String baseline =
        Files.readString(Path.of("src/main/resources/db/migration/V000__baseline.sql"))
            .replace("\r\n", "\n")
            .trim();
    assertEquals(expected, baseline);
  }

  @Test
  void entityListIncludesAllApplicationEntities() throws Exception {
    Path sourceRoot = Path.of("src/main/java");
    String descriptor = Files.readString(Path.of("src/test/resources/META-INF/persistence.xml"));
    try (var files = Files.walk(sourceRoot)) {
      for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
        if (Files.readString(file).matches("(?s).*\\n\\s*@Entity(?:\\s|\\().*")) {
          String name = sourceRoot.relativize(file).toString().replace('\\', '/');
          name = name.substring(0, name.length() - ".java".length()).replace('/', '.');
          assertTrue(descriptor.contains("<class>" + name + "</class>"), name);
        }
      }
    }
  }

  @Test
  void versionColumnIsAddedByV001() throws Exception {
    String migration =
        Files.readString(
            Path.of("src/main/resources/db/migration/V001__configuration_set_locking.sql"));
    assertTrue(
        migration.contains(
            "ALTER TABLE configuration_set ADD COLUMN record_version bigint NOT NULL DEFAULT 0;"));
  }

  @Test
  void identityConstraintsAreAddedByV004() throws Exception {
    String migration =
        Files.readString(Path.of("src/main/resources/db/migration/V004__user_organization_constraints.sql"));
    assertTrue(migration.contains("ALTER TABLE app_user ALTER COLUMN organization_id SET NOT NULL;"));
    assertTrue(migration.contains("UNIQUE (managed_id);"));
  }
}
