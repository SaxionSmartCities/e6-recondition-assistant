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
import java.util.Optional;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobEvidenceDao;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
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
    lenient().when(authorization.authorizeJob("1", false)).thenReturn(user);
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    lenient().when(job.getId()).thenReturn(1L);
    lenient().when(job.getOrganizationId()).thenReturn(10L);
    lenient().when(authorization.job("1", false)).thenReturn(job);
    lenient().when(authorization.job("1", true)).thenReturn(job);
  }

  @Test void rejectsInvalidInputAndCrossTenantBeforeStorage() {
    assertThrows(BadRequestException.class, () -> service.upload("1", "bad", "image/jpeg", JPEG));
    assertThrows(BadRequestException.class, () -> service.upload("1", ID, "image/png", JPEG));
    assertThrows(BadRequestException.class, () -> service.upload("1", ID, "image/jpeg", new byte[JobEvidenceService.MAX_BYTES + 1]));
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("1", false);
    assertThrows(ForbiddenException.class, () -> service.upload("1", ID, "image/jpeg", JPEG));
    verifyNoInteractions(em);
  }

  @Test void storageFailurePropagates() {
    when(em.createNativeQuery(anyString())).thenThrow(new IllegalStateException("unavailable"));
    assertThrows(IllegalStateException.class, () -> service.upload("1", ID, "image/jpeg", JPEG));
  }

  @Test void validatesEveryReferenceAgainstJobAndTenant() {
    Query select = mock(Query.class, RETURNS_SELF);
    when(em.createNativeQuery(startsWith("select"))).thenReturn(select);
    when(select.getResultList()).thenReturn(
        Collections.singletonList(new Object[] {1L, 10L, "image/jpeg", "hash", JPEG}));
    service.validateReferences("1", List.of(ID));
    when(select.getResultList()).thenReturn(
        Collections.singletonList(new Object[] {2L, 10L, "image/jpeg", "hash", JPEG}),
        Collections.singletonList(new Object[] {1L, 11L, "image/jpeg", "hash", JPEG}),
        Collections.emptyList());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("1", List.of(ID)));
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("1", List.of(ID)));
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("1", List.of(ID)));
    assertThrows(BadRequestException.class, () -> service.validateReferences("1", List.of("https://example.com/image.jpg")));
    assertThrows(BadRequestException.class, () -> service.validateReferences("1", java.util.Arrays.asList((String) null)));
  }

  @Test void validatesAllReferencesAndAllowsNoReferences() {
    service.validateReferences("1", null);
    service.validateReferences("1", List.of());
    verifyNoInteractions(em);
    Query select = mock(Query.class, RETURNS_SELF);
    when(em.createNativeQuery(startsWith("select"))).thenReturn(select);
    when(select.getResultList()).thenReturn(
        Collections.singletonList(new Object[] {1L, 10L, "image/jpeg", "hash", JPEG}),
        Collections.emptyList());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.validateReferences("1",
        List.of(ID, "253d8c64-84b4-4d92-b2d8-15dc0c59a0ee")));
    verify(select, times(2)).getResultList();
  }

  @Test void retryMatchesStoredContentAndConflictsAreRejected() throws Exception {
    Query insert = mock(Query.class, RETURNS_SELF);
    Query select = mock(Query.class, RETURNS_SELF);
    when(em.createNativeQuery(startsWith("insert"))).thenReturn(insert);
    when(em.createNativeQuery(startsWith("select"))).thenReturn(select);
    String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(JPEG));
    when(select.getResultList()).thenReturn(Collections.singletonList(new Object[] {1L, 10L, "image/jpeg", sha, JPEG}));
    assertEquals(ID, service.upload("1", ID, "image/jpeg", JPEG).evidenceId());
    assertEquals(ID, service.upload("1", ID, "image/jpeg", JPEG).evidenceId());
    verify(insert, times(2)).setParameter("id", ID);
    verify(insert, times(2)).setParameter("job", 1L);
    verify(insert, times(2)).setParameter("org", 10L);
    verify(insert, times(2)).setParameter("actor", 7L);
    verify(insert, times(2)).setParameter("type", "image/jpeg");
    verify(insert, times(2)).setParameter("sha", sha);
    verify(insert, times(2)).setParameter("bytes", JPEG);
    verify(select, times(2)).setParameter("id", ID);
    when(select.getResultList()).thenReturn(Collections.singletonList(new Object[] {2L, 10L, "image/jpeg", sha, JPEG}));
    assertEquals(409, assertThrows(ClientErrorException.class,
        () -> service.upload("1", ID, "image/jpeg", JPEG)).getResponse().getStatus());
  }

  @Test void permissionMatrixUsesVerifiedRolesAndRestrictsWrites() {
    for (String role : List.of("operator", "technician", "supervisor", "administrator")) {
      for (boolean sameOrg : List.of(true, false)) {
        for (boolean assigned : List.of(true, false)) {
          var auth = spy(new JobAuthorization());
          auth.identity = mock(SecurityIdentity.class);
          auth.tokenMapper = mock(KeycloakJwtUserMapper.class);
          auth.users = mock(UserDao.class);
          var token = mock(JsonWebToken.class);
          var org = new Organization();
          org.setId(10L); org.setManagedId("org"); org.setStatus(OrgStatusType.ACTIVE);
          var user = new User();
          user.setId(7L); user.setStatus(UserStatusType.ACTIVE); user.setOrganization(org); user.setRoles(Set.of(role));
          var claims = new User();
          claims.setIssuer("issuer"); claims.setSubject("subject"); claims.setOrganization(org); claims.setRoles(Set.of(role));
          when(auth.identity.getToken()).thenReturn(token);
          when(auth.identity.getRealUser()).thenReturn(user);
          when(auth.tokenMapper.mapToUser(token)).thenReturn(claims);
          when(auth.users.findByIssuerSubject(anyString(), anyString(), anyString())).thenReturn(Optional.of(user));
          var job = mock(Job.class);
          lenient().when(job.getId()).thenReturn(1L);
          when(job.getOrganizationId()).thenReturn(sameOrg ? 10L : 11L);
          lenient().when(job.getOperatorId()).thenReturn(assigned ? 7L : 8L);
          doReturn(job).when(auth).job("1", false);
          lenient().doReturn(job).when(auth).job("1", true);
          lenient().doNothing().when(auth).requireLegacyJob(job);
          var dao = mock(JobEvidenceDao.class);
          var target = new JobEvidenceService(); target.authorization = auth; target.evidenceDao = dao;
          boolean canRead = sameOrg || role.equals("administrator");
          boolean canWrite = sameOrg && (assigned || !role.equals("operator"));
          String scenario = role + " sameOrg=" + sameOrg + " assigned=" + assigned;
          if (canRead) {
            when(dao.find(ID)).thenReturn(Optional.empty());
            assertThrows(jakarta.ws.rs.NotFoundException.class, () -> target.get("1", ID), scenario);
            verify(dao).find(ID);
          } else {
            assertThrows(ForbiddenException.class, () -> target.get("1", ID), scenario);
            verifyNoInteractions(dao);
          }
          if (canWrite) {
            assertThrows(jakarta.ws.rs.NotFoundException.class, () -> target.upload("1", ID, "image/jpeg", JPEG), scenario);
            verify(dao).insertIfAbsent(eq(ID), eq(1L), eq(10L), eq(7L), eq("image/jpeg"), anyString(), eq(JPEG));
          } else {
            assertThrows(ForbiddenException.class, () -> target.upload("1", ID, "image/jpeg", JPEG), scenario);
            verify(dao, never()).insertIfAbsent(anyString(), anyLong(), anyLong(), anyLong(), anyString(), anyString(), any());
          }
          reset(dao);
          claims.setRoles(Set.of());
          assertThrows(ForbiddenException.class, () -> target.get("1", ID), scenario);
          assertThrows(ForbiddenException.class, () -> target.upload("1", ID, "image/jpeg", JPEG), scenario);
          verifyNoInteractions(dao);
        }
      }
    }
  }

  @Test void rejectsWorkflowEvidenceWritesBeforeStorage() {
    doThrow(new ClientErrorException("Legacy only", 409)).when(authorization).requireLegacyJob(any());
    assertEquals(409, assertThrows(ClientErrorException.class,
        () -> service.upload("1", ID, "image/jpeg", JPEG)).getResponse().getStatus());
    verifyNoInteractions(em);
  }
}
