package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Persistence;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BaselineSchemaTest {
  @Test
  void baselineContainsHibernateTables(@TempDir Path tempDir) throws Exception {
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
    String baseline =
        Files.readString(Path.of("src/main/resources/db/migration/V000__baseline.sql"))
            .toLowerCase(java.util.Locale.ROOT);
    String jobMigration =
        Files.readString(Path.of("src/main/resources/db/migration/V005__job_persistence.sql"))
            .toLowerCase(java.util.Locale.ROOT);
    var tables = java.util.regex.Pattern.compile("(?m)^create table (\\w+) ").matcher(generated);
    int count = 0;
    while (tables.find()) {
      String name = tables.group(1);
      assertTrue(baseline.contains("create table public." + name + " (")
          || jobMigration.contains("create table " + name + " ("), name);
      count++;
    }
    assertTrue(count > 0);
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

}
