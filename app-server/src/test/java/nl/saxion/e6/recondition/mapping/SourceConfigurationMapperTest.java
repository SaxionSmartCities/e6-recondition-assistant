package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.service.dto.SourceConfiguration;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class SourceConfigurationMapperTest {
  @Test
  void mapsOnlySourceIdentityAndSetDescription() {
    var set = new ConfigurationSet();
    set.setId(8L);
    set.setDisplayName("Workshop");
    set.setScopeType(ConfigSetScopeType.ORGANIZATION);
    var organization = new Organization();
    organization.setDisplayName("Acme");
    set.setOrganization(organization);
    var version = new ConfigurationVersion();
    version.setId(12L);
    version.setVersionNumber(3);
    version.setConfigurationSet(set);
    var source = Mappers.getMapper(SourceConfigurationMapper.class).map(version);
    assertEquals(new SourceConfiguration(12L, 3, 8L, "Workshop", ConfigSetScopeType.ORGANIZATION, "Acme"), source);
    set.setDisplayName("Changed");
    organization.setDisplayName("Renamed");
    assertEquals("Workshop", source.displayName());
    assertEquals("Acme", source.organizationName());
    set.setOrganization(null);
    assertEquals(null, Mappers.getMapper(SourceConfigurationMapper.class).map(version).organizationName());
  }
}