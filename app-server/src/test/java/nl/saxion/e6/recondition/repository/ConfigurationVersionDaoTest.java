package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.Organization;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationVersionDaoTest {
  @Mock EntityManager em;
  @InjectMocks ConfigurationVersionDao dao;

  @Test
  void rejectsFamilySelectionForBothScopesWithoutQuerying() {
    var family = new DeviceFamily();
    var organization = new Organization();
    var global = assertThrows(IllegalStateException.class,
        () -> dao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL));
    var scoped = assertThrows(IllegalStateException.class,
        () -> dao.findEffectiveForFamily(family, organization, ConfigSetScopeType.ORGANIZATION));
    assertEquals("Configuration selection is temporarily unavailable", global.getMessage());
    assertEquals(global.getMessage(), scoped.getMessage());
    verifyNoInteractions(em);
  }
}