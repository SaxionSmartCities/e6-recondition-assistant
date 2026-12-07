package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

class PersistenceUnitEntityParityTest {
  @Test
  void productionAndFullTestPersistenceUnitsListTheSameEntities() throws Exception {
    assertEquals(
        classes("src/test/resources/META-INF/persistence.xml", "migration-metadata"),
        classes("src/main/resources/META-INF/persistence.xml", "pu-ra"));
  }

  private static Set<String> classes(String path, String unitName) throws Exception {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    var document = factory.newDocumentBuilder().parse(Path.of(path).toFile());
    var units = document.getElementsByTagNameNS("*", "persistence-unit");
    for (int i = 0; i < units.getLength(); i++) {
      var unit = (Element) units.item(i);
      if (unitName.equals(unit.getAttribute("name"))) {
        var nodes = unit.getElementsByTagNameNS("*", "class");
        Set<String> result = new TreeSet<>();
        for (int j = 0; j < nodes.getLength(); j++) {
          result.add(nodes.item(j).getTextContent().trim());
        }
        return result;
      }
    }
    throw new IllegalStateException("Missing persistence unit: " + unitName);
  }
}