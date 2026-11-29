package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSection;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.recondition.api.v1.model.EscalationDecision;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.Rule;
import nl.saxion.e6.recondition.api.v1.model.RuleType;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.mapping.EscalationResolutionMapper;
import nl.saxion.e6.recondition.mapping.StepActionMapper;
import nl.saxion.e6.recondition.mapping.WorkflowConfigMapper;
import nl.saxion.e6.recondition.service.ConfigurationService;
import nl.saxion.e6.recondition.service.JobConfigurationSnapshotService;
import nl.saxion.e6.recondition.service.JobService;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class JobsResourceSnapshotMappingTest {
  @Mock private Logger logger;
  @Mock private JobService jobService;
  @Mock private JobConfigurationSnapshotService snapshotService;
  @Mock private ConfigurationService configurationService;
  @Mock private StepActionMapper stepActionMapper;
  @Spy private EscalationResolutionMapper escalationResolutionMapper = Mappers.getMapper(EscalationResolutionMapper.class);
  @Mock private DeviceType deviceType;
  @Mock private Organization organization;
  @Spy private ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
  @Spy private WorkflowConfigMapper workflowConfigMapper = Mappers.getMapper(WorkflowConfigMapper.class);
  @InjectMocks private JobsResource resource;

  @Test
  void allFlowsDecodePersistedSnapshotAndPassItsIdAndMetadata() throws Exception {
    var safety = new Rule().ruleKey("check").sortOrder(1).riskAction("LOCK_JOB")
        .photoRequired(Rule.PhotoRequiredEnum.YES);
    var repair = new Rule().ruleKey("repair").sortOrder(2).fixable(true)
        .correctiveAction("Replace part").photoRequired(Rule.PhotoRequiredEnum.ON_UNACCEPTABLE_OUTCOME);
    var first = new Rule().ruleKey("inspect").sortOrder(1).fixable(false);
    var inspection = new ConfigurationSection().sortOrder(2).required(true)
        .sectionDefinition(new ConfigSectionDefinition().sectionKey("inspection")
            .displayName("Inspection").ruleType(RuleType.INSPECTION_POINT))
        .rules(List.of(repair, first));
    var safetySection = new ConfigurationSection().sortOrder(1).required(true)
        .sectionDefinition(new ConfigSectionDefinition().sectionKey("safety")
            .displayName("Safety").ruleType(RuleType.SAFETY_GATE))
        .rules(List.of(safety));
    var version = new ConfigurationVersion().id(10L).versionNumber(2).schemaVersion("1")
        .sourceConfigurations(List.of(new ConfigurationVersion().id(3L)))
        .configurationSections(List.of(inspection, safetySection));
    var payload = new ConfigurationPayload();
    payload.setPayload(objectMapper.writeValueAsString(version));

    when(jobService.resolveStartTarget(1L, 42L))
        .thenReturn(new JobService.StartTarget(organization, deviceType));
    when(snapshotService.pin(deviceType, organization)).thenReturn(501L);
    when(jobService.getPinnedConfigurationPayloadId("job-1", false)).thenReturn(502L);
    when(jobService.getPinnedConfigurationPayloadId("job-1", true)).thenReturn(503L);
    when(configurationService.getConfigurationPayloadById(501L)).thenReturn(payload);
    when(configurationService.getConfigurationPayloadById(502L)).thenReturn(payload);
    when(configurationService.getConfigurationPayloadById(503L)).thenReturn(payload);

    var request = new StartJobRequest(1L, "SN-123");
    request.setOrganizationId(42L);
    try (Response response = resource.startJob(request)) {
      assertEquals(201, response.getStatus());
    }
    try (Response response = resource.submitStepAction("job-1", "key", new StepSubmission("inspect", 1L))) {
      assertEquals(200, response.getStatus());
    }
    try (Response response = resource.resolveEscalation("job-1",
        new EscalationResolution(EscalationDecision.UNLOCK_AND_PROCEED, "ok"))) {
      assertEquals(200, response.getStatus());
    }

    var start = ArgumentCaptor.forClass(WorkflowConfig.class);
    var submission = ArgumentCaptor.forClass(WorkflowConfig.class);
    var escalation = ArgumentCaptor.forClass(WorkflowConfig.class);
    verify(jobService).startJob(eq(1L), eq("SN-123"), eq(42L), eq(501L), start.capture());
    verify(jobService).submitStepAction(eq("job-1"), eq("key"), any(), eq(502L), submission.capture());
    verify(jobService).resolveEscalation(eq("job-1"), any(), eq(503L), escalation.capture());
    for (WorkflowConfig config : List.of(start.getValue(), submission.getValue(), escalation.getValue())) {
      assertEquals(10L, config.configurationVersionId());
      assertEquals(2, config.versionNumber());
      assertEquals("1", config.schemaVersion());
      assertEquals(List.of(3L), config.sourceVersionIds());
      assertEquals(List.of("safety", "inspection"), config.sections().stream().map(s -> s.sectionKey()).toList());
      assertEquals(Map.of("risk_action", "LOCK_JOB", "photo_required", "YES"),
          config.sections().get(0).rules().get(0).metadata());
      assertEquals(List.of("inspect", "repair"), config.sections().get(1).rules().stream().map(r -> r.ruleKey()).toList());
      assertEquals(Map.of("fixable", true, "corrective_action", "Replace part",
          "photo_required", "ON_UNACCEPTABLE_OUTCOME"), config.sections().get(1).rules().get(1).metadata());
    }
  }
}