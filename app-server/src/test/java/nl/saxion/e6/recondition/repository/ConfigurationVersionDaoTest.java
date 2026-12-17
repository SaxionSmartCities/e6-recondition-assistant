package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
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
  void findPublishedForOrganization_NullReturnsEmptyWithoutQuery() {
    assertEquals(List.of(), dao.findPublishedForOrganization(null));
    verifyNoInteractions(em);
  }

  @Test
  void findAvailableDeviceScope_ResolvesAvailableFamiliesAndTypes() {
    // Family 204: family-only start enabled
    var familySet204 = new ConfigurationSet();
    var family204 = new DeviceFamily(204);
    familySet204.setDeviceFamily(family204);
    var vFamily204 = new ConfigurationVersion();
    vFamily204.setConfigurationSet(familySet204);
    vFamily204.setFamilyOnlyStart(true);

    // Family 205: family-only start disabled
    var familySet205 = new ConfigurationSet();
    var family205 = new DeviceFamily(205);
    familySet205.setDeviceFamily(family205);
    var vFamily205 = new ConfigurationVersion();
    vFamily205.setConfigurationSet(familySet205);
    vFamily205.setFamilyOnlyStart(false);

    // Type 10: in family 204, typeUsesFamily = true (family 204 is published -> available)
    var typeSet10 = new ConfigurationSet();
    var type10 = new DeviceType();
    type10.setId(10L);
    type10.setDeviceFamily(family204);
    typeSet10.setDeviceType(type10);
    var vType10 = new ConfigurationVersion();
    vType10.setConfigurationSet(typeSet10);
    vType10.setTypeUsesFamily(true);

    // Type 11: in family 999 (not published), typeUsesFamily = true -> excluded
    var typeSet11 = new ConfigurationSet();
    var type11 = new DeviceType();
    type11.setId(11L);
    type11.setDeviceFamily(new DeviceFamily(999));
    typeSet11.setDeviceType(type11);
    var vType11 = new ConfigurationVersion();
    vType11.setConfigurationSet(typeSet11);
    vType11.setTypeUsesFamily(true);

    // Type 12: typeUsesFamily = false (standalone -> available)
    var typeSet12 = new ConfigurationSet();
    var type12 = new DeviceType();
    type12.setId(12L);
    typeSet12.setDeviceType(type12);
    var vType12 = new ConfigurationVersion();
    vType12.setConfigurationSet(typeSet12);
    vType12.setTypeUsesFamily(false);

    @SuppressWarnings("unchecked")
    TypedQuery<ConfigurationVersion> query = mock(TypedQuery.class, RETURNS_SELF);
    when(em.createQuery(anyString(), eq(ConfigurationVersion.class))).thenReturn(query);
    when(query.getResultList()).thenReturn(List.of(vFamily204, vFamily205, vType10, vType11, vType12));

    var scope = dao.findAvailableDeviceScope(1L);

    assertEquals(java.util.Set.of(10L, 12L), scope.availableTypeIds());
    assertEquals(java.util.Set.of(204L), scope.availableFamilyIds());
    assertEquals(java.util.Set.of(11L), scope.excludedTypeIds());
  }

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