package nl.saxion.e6.recondition.service.preview;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAuthorizedException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.security.PreviewTokenCodec;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkflowPreviewServiceTest {
  private final WorkflowPreviewService service = new WorkflowPreviewService();
  private final User actor = mock(User.class);
  private final Organization organization = mock(Organization.class);

  @BeforeEach
  void setup() {
    service.identity = mock(SecurityIdentity.class);
    service.tokens = mock(PreviewTokenCodec.class);
    service.payloads = mock(ConfigurationPayloadDao.class);
    when(service.identity.getRealUser()).thenReturn(actor);
    when(actor.getStatus()).thenReturn(UserStatusType.ACTIVE);
    when(actor.getOrganization()).thenReturn(organization);
    when(actor.getRoles()).thenReturn(Set.of("SUPERVISOR"));
    when(organization.getId()).thenReturn  (1L);
  }

  @Test
  void rejectsAnonymousAndWorkerBeforeTokenLookup() {
    when(service.identity.isAnonymous()).thenReturn(true);
    assertThrows(NotAuthorizedException.class, () -> service.execute(new WorkflowPreviewService.Request("x", List.of())));
    when(service.identity.isAnonymous()).thenReturn(false);
    when(service.identity.isWorker()).thenReturn(true);
    assertThrows(ForbiddenException.class, () -> service.execute(new WorkflowPreviewService.Request("x", List.of())));
    verifyNoInteractions(service.tokens, service.payloads);
  }

  @Test
  void rejectsMalformedAndCrossOrganizationTokensWithoutSnapshotLookup() {
    when(service.tokens.verify("invalid")).thenReturn(Optional.empty());
    assertThrows(BadRequestException.class, () -> service.execute(new WorkflowPreviewService.Request("invalid", List.of())));
    when(service.tokens.verify("other")).thenReturn(Optional.of(new PreviewTokenCodec.Claims(5, "digest", 2, Instant.MAX)));
    assertThrows(ForbiddenException.class, () -> service.execute(new WorkflowPreviewService.Request("other", List.of())));
    verifyNoInteractions(service.payloads);
  }

  @Test
  void rejectsOversizedHistoryBeforeTokenLookup() {
    var events = Collections.nCopies(WorkflowPreviewReplay.MAX_EVENTS + 1,
        new WorkflowPreviewService.Event(null, null, null, null, null, null));
    assertThrows(BadRequestException.class, () -> service.execute(new WorkflowPreviewService.Request("x", events)));
    verifyNoInteractions(service.tokens, service.payloads);
  }

  @Test
  void replaysValidSnapshotAndRejectsStaleCursor() throws Exception {
    var cursor = new WorkflowCursor("section", "first");
    var rule = new WorkflowSnapshot.Rule("first", RuleType.INSPECTION_POINT, "First", "",
        BigDecimal.ONE, null, null);
    var section = new WorkflowSnapshot.Section("section", "section", "Section", WorkflowPhaseType.INSPECTION,
        List.of(rule), BigDecimal.valueOf(3), BigDecimal.valueOf(7), true);
    var snapshot = new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1,
        nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED,
        new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", nl.saxion.e6.recondition.domain.ConfigSetScopeType.ORGANIZATION))), List.of(section), java.util.Map.of(), false, false);
    service.mapper = new ObjectMapper();
    String json = service.mapper.writeValueAsString(snapshot);
    String checksum = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
        .digest(json.getBytes(StandardCharsets.UTF_8)));
    var payload = mock(ConfigurationPayload.class);
    when(payload.getPayload()).thenReturn(json);
    when(payload.getChecksum()).thenReturn(checksum);
    when(payload.getSchemaVersion()).thenReturn("workflow-snapshot/3");
    when(service.tokens.verify("valid")).thenReturn(Optional.of(new PreviewTokenCodec.Claims(5, checksum, 1, Instant.MAX)));
    when(service.payloads.find(5L)).thenReturn(Optional.of(payload));

    var event = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.ANSWER, cursor,
        WorkflowExecution.Outcome.PASS, null, null, null);
    assertEquals(WorkflowExecution.Status.COMPLETED,
        service.execute(new WorkflowPreviewService.Request("valid", List.of(event))).status());

    var techReview = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.COMMAND, cursor,
        null, WorkflowExecution.Command.TECH_REVIEW, null, null, null, null);
    var repairReview = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.REVIEW, cursor,
        null, null, WorkflowExecution.Decision.REPAIR, null, null, "repair justification");
    var inRepair = service.execute(new WorkflowPreviewService.Request("valid", List.of(techReview, repairReview)));
    assertEquals(WorkflowExecution.Status.IN_REPAIR, inRepair.status());

    var repairDone = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.REPAIR_DECISION, cursor,
        null, null, null, WorkflowExecution.RepairDecision.REPAIR_DONE, null, "repaired capacitor");
    var repaired = service.execute(new WorkflowPreviewService.Request("valid", List.of(techReview, repairReview, repairDone)));
    assertEquals(WorkflowExecution.Status.REPAIRED, repaired.status());

    var stale = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.ANSWER,
        new WorkflowCursor("section", "other"), WorkflowExecution.Outcome.PASS, null, null, null);
    assertThrows(BadRequestException.class, () -> service.execute(new WorkflowPreviewService.Request("valid", List.of(stale))));
    when(payload.getSchemaVersion()).thenReturn("wrong");
    assertThrows(IllegalStateException.class, () -> service.execute(new WorkflowPreviewService.Request("valid", List.of())));
    when(payload.getSchemaVersion()).thenReturn("workflow-snapshot/3");
    when(payload.getPayload()).thenReturn(json + " ");
    assertThrows(IllegalStateException.class, () -> service.execute(new WorkflowPreviewService.Request("valid", List.of())));
  }
}