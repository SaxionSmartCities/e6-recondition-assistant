package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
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
  void publishedSelectionQueriesOnlyRequestedOrganizationAndTargets() {
    var type = new DeviceType();
    var family = new DeviceFamily();
    type.setDeviceFamily(family);
    var org = new Organization();
    @SuppressWarnings("unchecked")
    TypedQuery<ConfigurationVersion> query = mock(TypedQuery.class, RETURNS_SELF);
    when(em.createQuery(anyString(), eq(ConfigurationVersion.class))).thenReturn(query);
    var result = List.of(new ConfigurationVersion());
    when(query.getResultList()).thenReturn(result);

    assertEquals(result, dao.publishedForOrganization(type, org));
    verify(em).createQuery(argThat(jpql -> jpql.contains("v.status = :status")
        && jpql.contains("v.configurationSet.scopeType = :scope")
        && jpql.contains("v.configurationSet.organization = :organization")
        && jpql.contains("v.configurationSet.deviceType = :type")
        && jpql.contains("v.configurationSet.deviceFamily = :family")), eq(ConfigurationVersion.class));
    verify(query).setParameter("status", ConfigVersionStateType.PUBLISHED);
    verify(query).setParameter("scope", ConfigSetScopeType.ORGANIZATION);
    verify(query).setParameter("organization", org);
    verify(query).setParameter("type", type);
    verify(query).setParameter("family", family);
  }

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