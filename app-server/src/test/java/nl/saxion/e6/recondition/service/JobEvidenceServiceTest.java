package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobEvidenceDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobEvidenceServiceTest {
  private static final String ID = "d97f7e65-e766-457a-b955-fc3b919143ae";
  private static final byte[] JPEG = {(byte) 255, (byte) 216, (byte) 255, 1};
  @Mock JobAuthorization authorization;
  @Mock EntityManager em;
  @InjectMocks JobEvidenceDao evidenceDao;
  JobEvidenceService service;

  @BeforeEach void setup() {
    service = new JobEvidenceService();
    service.authorization = authorization;
    service.evidenceDao = evidenceDao;
    User user = new User();
    user.setId(7L);
    user.setRoles(Set.of("operator"));
    Organization org = new Organization();
    org.setId(10L);
    user.setOrganization(org);
    lenient().when(authorization.authorizeJob("job", false)).thenReturn(user);
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    lenient().when(job.getOrganizationId()).thenReturn(10L);
    lenient().when(authorization.job("job", false)).thenReturn(job);
    lenient().when(authorization.job("job", true)).thenReturn(job);
  }

  @Test void rejectsInvalidInputAndCrossTenantBeforeStorage() {
    assertThrows(BadRequestException.class, () -> service.upload("job", "bad", "image/jpeg", JPEG));
    assertThrows(BadRequestException.class, () -> service.upload("job", ID, "image/png", JPEG));
    assertThrows(BadRequestException.class, () -> service.upload("job", ID, "image/jpeg", new byte[JobEvidenceService.MAX_BYTES + 1]));
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("job", false);
    assertThrows(ForbiddenException.class, () -> service.upload("job", ID, "image/jpeg", JPEG));
    verifyNoInteractions(em);
  }

  @Test void storageFailurePropagates() {
    when(em.createNativeQuery(anyString())).thenThrow(new IllegalStateException("unavailable"));
    assertThrows(IllegalStateException.class, () -> service.upload("job", ID, "image/jpeg", JPEG));
  }

  @Test void validatesEveryReferenceAgainstJobAndTenant() {
    Query select = mock(Query.class, RETURNS_SELF);
    when(em.createNativeQuery(startsWith("select"))).thenReturn(select);
    when(select.getResultList()).thenReturn(
        Collections.singletonList(new Object[] {"job", 10L, "image/jpeg", "hash", JPEG}));
    service.validateReferences("job", List.of(ID));
    when(select.getResultList()).thenReturn(
        Collections.singletonList(new Object[] {"other", 10L, "image/jpeg", "hash", JPEG}),
        Collections.singletonList(new Object[] {"job", 11L, "image/jpeg", "hash", JPEG}),
        Collections.emptyList());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("job", List.of(ID)));
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("job", List.of(ID)));
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("job", List.of(ID)));
    assertThrows(BadRequestException.class, () -> service.validateReferences("job", List.of("https://example.com/image.jpg")));
    assertThrows(BadRequestException.class, () -> service.validateReferences("job", java.util.Arrays.asList((String) null)));
  }

  @Test void validatesAllReferencesAndAllowsNoReferences() {
    service.validateReferences("job", null);
    service.validateReferences("job", List.of());
    verifyNoInteractions(em);
    Query select = mock(Query.class, RETURNS_SELF);
    when(em.createNativeQuery(startsWith("select"))).thenReturn(select);
    when(select.getResultList()).thenReturn(
        Collections.singletonList(new Object[] {"job", 10L, "image/jpeg", "hash", JPEG}),
        Collections.emptyList());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("job",
        List.of(ID, "253d8c64-84b4-4d92-b2d8-15dc0c59a0ee")));
    verify(select, times(2)).getResultList();
  }

  @Test void retryMatchesStoredContentAndConflictsAreRejected() throws Exception {
    Query insert = mock(Query.class, RETURNS_SELF);
    Query select = mock(Query.class, RETURNS_SELF);
    when(em.createNativeQuery(startsWith("insert"))).thenReturn(insert);
    when(em.createNativeQuery(startsWith("select"))).thenReturn(select);
    String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(JPEG));
    when(select.getResultList()).thenReturn(Collections.singletonList(new Object[] {"job", 10L, "image/jpeg", sha, JPEG}));
    assertEquals(ID, service.upload("job", ID, "image/jpeg", JPEG).evidenceId());
    assertEquals(ID, service.upload("job", ID, "image/jpeg", JPEG).evidenceId());
    verify(insert, times(2)).setParameter("id", ID);
    verify(insert, times(2)).setParameter("job", "job");
    verify(insert, times(2)).setParameter("org", 10L);
    verify(insert, times(2)).setParameter("actor", 7L);
    verify(insert, times(2)).setParameter("type", "image/jpeg");
    verify(insert, times(2)).setParameter("sha", sha);
    verify(insert, times(2)).setParameter("bytes", JPEG);
    verify(select, times(2)).setParameter("id", ID);
    when(select.getResultList()).thenReturn(Collections.singletonList(new Object[] {"other", 10L, "image/jpeg", sha, JPEG}));
    assertEquals(409, assertThrows(ClientErrorException.class,
        () -> service.upload("job", ID, "image/jpeg", JPEG)).getResponse().getStatus());
  }
}
