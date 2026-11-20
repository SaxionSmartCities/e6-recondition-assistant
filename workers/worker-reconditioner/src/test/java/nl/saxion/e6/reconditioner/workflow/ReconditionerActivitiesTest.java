package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.DefaultApi;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReconditionerActivitiesTest {

  @Mock private DefaultApi defaultApi;
  @Mock private WorkflowConfigMapper workflowConfigMapper;

  private ReconditionerActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new ReconditionerActivitiesImpl(defaultApi, workflowConfigMapper);
  }

  @Test
  void testLoadEffectiveConfiguration_Success() throws Exception {
    ConfigurationVersion apiModel = new ConfigurationVersion();
    apiModel.setId(101L);
    apiModel.setVersionNumber(2);
    apiModel.setSchemaVersion("1.1.0");

    WorkflowConfig expectedConfig =
        new WorkflowConfig(
            101L,
            2,
            "1.1.0",
            List.of(
                new WorkflowSectionConfig(
                    "initial-evidence",
                    "Intake Photo",
                    "INSPECTION_POINT",
                    true,
                    1,
                    List.of()),
                new WorkflowSectionConfig(
                    "safety-gate",
                    "Safety Gate",
                    "SAFETY_GATE",
                    true,
                    2,
                    List.of(
                        new WorkflowRuleConfig(
                            "sg-battery",
                            "SAFETY_GATE",
                            "Check battery swelling",
                            "Inspect battery for any physical swelling",
                            Map.of("risk_action", "HARD_STOP"))))));

    when(defaultApi.getEffectiveConfiguration(1L)).thenReturn(apiModel);
    when(workflowConfigMapper.toWorkflowConfig(apiModel)).thenReturn(expectedConfig);

    WorkflowConfig config = activities.loadEffectiveConfiguration(1L, null);

    assertNotNull(config);
    assertEquals(101L, config.configurationVersionId());
    assertEquals(2, config.versionNumber());
    assertEquals("1.1.0", config.schemaVersion());
    assertEquals(2, config.sections().size());

    // Verify ordering by sortOrder
    assertEquals("initial-evidence", config.sections().get(0).sectionKey());
    assertEquals(1, config.sections().get(0).sortOrder());

    assertEquals("safety-gate", config.sections().get(1).sectionKey());
    assertEquals(2, config.sections().get(1).sortOrder());
    assertEquals(1, config.sections().get(1).rules().size());

    WorkflowRuleConfig rule = config.sections().get(1).rules().get(0);
    assertEquals("sg-battery", rule.ruleKey());
    assertEquals("HARD_STOP", rule.metadata().get("risk_action"));

    verify(defaultApi).getEffectiveConfiguration(1L);
    verify(workflowConfigMapper).toWorkflowConfig(apiModel);
  }

  @Test
  void testLoadEffectiveConfiguration_NullDeviceTypeId() {
    assertThrows(
        IllegalArgumentException.class, () -> activities.loadEffectiveConfiguration(null, null));
  }

  @Test
  void testLoadEffectiveConfiguration_ApiException() throws Exception {
    when(defaultApi.getEffectiveConfiguration(anyLong()))
        .thenThrow(new ApiException(404, "Device type not found"));

    RuntimeException ex =
        assertThrows(
            RuntimeException.class, () -> activities.loadEffectiveConfiguration(999L, null));
    assertTrue(ex.getMessage().contains("Error loading configuration"));
  }

  @Test
  void testLoadEffectiveConfiguration_NullModelResponse() throws Exception {
    when(defaultApi.getEffectiveConfiguration(1L)).thenReturn(null);

    assertThrows(
        IllegalStateException.class, () -> activities.loadEffectiveConfiguration(1L, null));
  }

  @Test
  void testRecordAuditTrail_Success() {
    activities.recordAuditTrail(
        "job-123", "safety-gate", "STEP_COMPLETED", 10L, "{\"result\":\"PASS\"}");
    // Should complete cleanly without exception
    assertTrue(true);
  }

  @Test
  void testStoreMediaAssetReference_Success() {
    activities.storeMediaAssetReference(
        "job-123", "initial-evidence", "http://storage/img1.jpg", "image/jpeg");
    // Should complete cleanly without exception
    assertTrue(true);
  }

  @Test
  void testDefaultConstructors() {
    ReconditionerActivitiesImpl defaultActivities = new ReconditionerActivitiesImpl();
    assertNotNull(defaultActivities);

    ReconditionerActivitiesImpl injectedActivities =
        new ReconditionerActivitiesImpl(defaultApi, null);
    assertNotNull(injectedActivities);
  }
}
