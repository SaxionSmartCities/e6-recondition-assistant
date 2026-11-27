package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionDescription;
import io.temporal.client.WorkflowStub;
import io.temporal.common.SearchAttributes;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.reconditioner.workflow.JobSearchAttributes;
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
  @Mock WorkflowClient client;
  @Mock EntityManager em;
  @Mock WorkflowStub stub;
  @Mock WorkflowExecutionDescription description;
  @InjectMocks JobEvidenceService service;

  @BeforeEach void setup() {
    User user = new User();
    user.setId(7L);
    user.setRoles(Set.of("operator"));
    Organization org = new Organization();
    org.setId(10L);
    user.setOrganization(org);
    lenient().when(authorization.authorizeJob("job", false)).thenReturn(user);
    lenient().when(client.newUntypedWorkflowStub("job")).thenReturn(stub);
    lenient().when(stub.describe()).thenReturn(description);
    lenient().when(description.getWorkflowType()).thenReturn("ReconditionerWorkflow");
    lenient().when(description.getTypedSearchAttributes()).thenReturn(SearchAttributes.newBuilder()
        .set(JobSearchAttributes.ORGANIZATION_ID, 10L).build());
  }

  @Test void rejectsInvalidInputAndCrossTenantBeforeStorage() {
    assertThrows(BadRequestException.class, () -> service.upload("job", "bad", "image/jpeg", JPEG));
    assertThrows(BadRequestException.class, () -> service.upload("job", ID, "image/png", JPEG));
    assertThrows(BadRequestException.class, () -> service.upload("job", ID, "image/jpeg", new byte[JobEvidenceService.MAX_BYTES + 1]));
    when(description.getTypedSearchAttributes()).thenReturn(SearchAttributes.newBuilder()
        .set(JobSearchAttributes.ORGANIZATION_ID, 11L).build());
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
    when(select.getResultList()).thenReturn(Collections.singletonList(new Object[] {"other", 10L, "image/jpeg", sha, JPEG}));
    assertEquals(409, assertThrows(ClientErrorException.class,
        () -> service.upload("job", ID, "image/jpeg", JPEG)).getResponse().getStatus());
  }
}
