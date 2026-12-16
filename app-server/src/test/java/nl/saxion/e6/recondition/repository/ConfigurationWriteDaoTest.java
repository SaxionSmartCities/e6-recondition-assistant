package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.Query;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationWriteDaoTest {
  @Mock EntityManager em;
  @Mock TypedQuery<Long> query;
  @InjectMocks ConfigurationSetDao sets;
  @InjectMocks DeviceTypeDao deviceTypes;
  @InjectMocks ConfigurationVersionDao versions;
  @Mock Query nativeQuery;

  @Test
  void findsParentsWithPessimisticWriteLocks() {
    DeviceType device = new DeviceType();
    ConfigurationSet set = new ConfigurationSet();
    when(em.find(DeviceType.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(device);
    when(em.find(ConfigurationSet.class, 2L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(set);
    assertSame(device, deviceTypes.findForUpdate(1L).orElseThrow());
    assertSame(set, sets.findForUpdate(2L).orElseThrow());
  }

  @Test
  void checksGlobalAndOrganizationDuplicates() {
    when(em.createQuery(anyString(), eq(Long.class))).thenReturn(query);
    when(query.setParameter(anyString(), org.mockito.ArgumentMatchers.any())).thenReturn(query);
    when(query.getSingleResult()).thenReturn(0L, 1L);
    assertFalse(sets.exists(1L, null, ConfigSetScopeType.GLOBAL));
    assertTrue(sets.exists(1L, 2L, ConfigSetScopeType.ORGANIZATION));
    verify(em).createQuery(org.mockito.ArgumentMatchers.argThat(q -> q.contains("s.organization is null")), eq(Long.class));
    verify(em).createQuery(org.mockito.ArgumentMatchers.argThat(q -> q.contains("s.organization.id = :organization")), eq(Long.class));
    verify(query).setParameter("organization", 2L);
  }

  @Test
  void locksGateButRejectsPublishedSelection() {
    when(em.createNativeQuery(anyString())).thenReturn(nativeQuery);
    when(nativeQuery.getSingleResult()).thenReturn(1);
    DeviceType type = new DeviceType();
    versions.lockPublicationGate();
    assertThrows(IllegalStateException.class,
        () -> versions.findPublished(type, null, ConfigSetScopeType.GLOBAL));
    verify(em).createNativeQuery(org.mockito.ArgumentMatchers.contains("for update"));
    verify(nativeQuery).getSingleResult();
    org.mockito.Mockito.verifyNoMoreInteractions(em);
  }

  @Test
  void countsVersionsBySet() {
    when(em.createQuery(anyString(), eq(Long.class))).thenReturn(query);
    when(query.setParameter("id", 42L)).thenReturn(query);
    when(query.getSingleResult()).thenReturn(3L);

    org.junit.jupiter.api.Assertions.assertEquals(3L, versions.countBySet(42L));
    verify(em).createQuery(org.mockito.ArgumentMatchers.argThat(q -> q.contains("count(v)") && q.contains("v.configurationSet.id = :id")), eq(Long.class));
    verify(query).setParameter("id", 42L);
  }

  @Test
  void cleansUpEmptySets() {
    Query deleteQuery = org.mockito.Mockito.mock(Query.class);
    when(em.createQuery(anyString())).thenReturn(deleteQuery);
    when(deleteQuery.executeUpdate()).thenReturn(5);

    org.junit.jupiter.api.Assertions.assertEquals(5, sets.cleanupEmptySets());
    verify(em).createQuery(org.mockito.ArgumentMatchers.contains("delete from ConfigurationSet"));
    verify(deleteQuery).executeUpdate();
  }
}