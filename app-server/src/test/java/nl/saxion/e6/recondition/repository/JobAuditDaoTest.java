package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.JobAudit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobAuditDaoTest {
  @Mock EntityManager em;
  @InjectMocks JobAuditDao dao;

  @Test
  void insertAndMatchBindCompleteEvent() {
    Query insert = mock(Query.class);
    @SuppressWarnings("unchecked")
    TypedQuery<Long> lookup = mock(TypedQuery.class);
    when(em.createNativeQuery(startsWith("insert"))).thenReturn(insert);
    when(em.createQuery(startsWith("select"), eq(Long.class))).thenReturn(lookup);
    when(insert.setParameter(anyString(), any())).thenReturn(insert);
    when(lookup.setParameter(anyString(), any())).thenReturn(lookup);
    when(insert.executeUpdate()).thenReturn(1, 0);
    when(lookup.getSingleResult()).thenReturn(1L, 0L);
    JobAudit event = new JobAudit("job", "event", 10, "STEP", "detail", "issuer", "worker");
    assertTrue(dao.insertIfAbsent(event));
    assertFalse(dao.insertIfAbsent(event));
    assertTrue(dao.matches(event));
    assertFalse(dao.matches(event));
    verify(lookup, times(2)).setParameter("subject", "worker");
    verify(lookup, times(2)).setParameter("org", 10L);
    verify(lookup, times(2)).setParameter("detail", "detail");
  }

  @Test
  void listScopesByJobAndOrganization() {
    @SuppressWarnings("unchecked")
    TypedQuery<JobAudit> query = mock(TypedQuery.class);
    when(em.createQuery(anyString(), eq(JobAudit.class))).thenReturn(query);
    when(query.setParameter(anyString(), any())).thenReturn(query);
    when(query.getResultList()).thenReturn(List.of());
    assertEquals(List.of(), dao.list("job", 10));
    verify(query).setParameter("job", "job");
    verify(query).setParameter("org", 10L);
  }
}