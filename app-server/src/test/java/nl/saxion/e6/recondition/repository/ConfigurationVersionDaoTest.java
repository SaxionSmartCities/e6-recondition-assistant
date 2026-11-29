package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationVersionDaoTest {
  @Mock EntityManager em;
  @Mock TypedQuery<ConfigurationVersion> query;
  @InjectMocks ConfigurationVersionDao dao;

  @BeforeEach
  void setUp() {
    when(em.createQuery(org.mockito.ArgumentMatchers.anyString(), eq(ConfigurationVersion.class)))
        .thenReturn(query);
  }

  @Test
  void findsGlobalFamilyVersionWithExpectedPredicates() {
    var family = new DeviceFamily();
    var version = new ConfigurationVersion();
    when(query.getResultList()).thenReturn(List.of(version));

    assertSame(version, dao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL).orElseThrow());
    verify(em).createQuery(argThat(q -> q.contains("cv.configurationSet.deviceFamily = :family")
        && q.contains(":organization is not null and cv.configurationSet.organization = :organization")
        && q.contains(":organization is null and cv.configurationSet.organization is null")
        && q.contains("cv.configurationSet.scopeType = :scopeType")), eq(ConfigurationVersion.class));
    verify(query).setParameter("family", family);
    verify(query).setParameter("organization", null);
    verify(query).setParameter("scopeType", ConfigSetScopeType.GLOBAL);
  }

  @Test
  void returnsEmptyForMissingOrganizationFamilyVersion() {
    var family = new DeviceFamily();
    var organization = new Organization();
    when(query.getResultList()).thenReturn(List.of());

    assertFalse(dao.findEffectiveForFamily(family, organization, ConfigSetScopeType.ORGANIZATION).isPresent());
    verify(query).setParameter("family", family);
    verify(query).setParameter("organization", organization);
    verify(query).setParameter("scopeType", ConfigSetScopeType.ORGANIZATION);
  }

  @Test
  void rejectsMultipleFamilyVersions() {
    when(query.getResultList()).thenReturn(List.of(new ConfigurationVersion(), new ConfigurationVersion()));
    assertThrows(IllegalStateException.class,
        () -> dao.findEffectiveForFamily(new DeviceFamily(), null, ConfigSetScopeType.GLOBAL));
  }
}