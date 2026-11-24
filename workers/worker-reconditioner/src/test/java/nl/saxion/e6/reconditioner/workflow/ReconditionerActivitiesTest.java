package nl.saxion.e6.reconditioner.workflow;

import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReconditionerActivitiesTest {

    @Mock
    private ApiClient apiClient;
    @Mock
    private WorkflowConfigMapper workflowConfigMapper;

    private ReconditionerActivitiesImpl activities;

    @BeforeEach
    void setUp() {
        activities = new ReconditionerActivitiesImpl(apiClient, workflowConfigMapper);
    }

    private ConfigurationVersion request(Long organizationId) throws ApiException {
        return apiClient.invokeAPI(
                eq("/deviceTypes/1/effective-configuration"), eq("GET"),
                argThat(params -> organizationId == null ? params.isEmpty()
                        : params.size() == 1 && "organizationId".equals(params.get(0).getName())
                        && organizationId.toString().equals(params.get(0).getValue())), isNull(),
                any(), any(), any(), eq("application/json"), isNull(),
                argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])), any());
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

        when(request(42L)).thenReturn(apiModel);
        when(workflowConfigMapper.toWorkflowConfig(apiModel)).thenReturn(expectedConfig);

        WorkflowConfig config = activities.loadEffectiveConfiguration(1L, 42L);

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

        verify(workflowConfigMapper).toWorkflowConfig(apiModel);
        verify(apiClient).invokeAPI(
                eq("/deviceTypes/1/effective-configuration"), eq("GET"),
                argThat(params -> params.size() == 1 && "organizationId".equals(params.get(0).getName())
                        && "42".equals(params.get(0).getValue())), isNull(),
                any(), any(), any(), eq("application/json"), isNull(),
                argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])), any());
    }

    @Test
    void testLoadEffectiveConfiguration_NoOrganizationOrActivityContext() throws Exception {
        ConfigurationVersion apiModel = new ConfigurationVersion();
        when(request(null)).thenReturn(apiModel);
        activities.loadEffectiveConfiguration(1L, null);
        verify(workflowConfigMapper).toWorkflowConfig(apiModel);
    }

    @Test
    void testLoadEffectiveConfiguration_InvalidDeviceType() {
        assertThrows(IllegalArgumentException.class, () -> activities.loadEffectiveConfiguration(null, null));
        assertThrows(IllegalArgumentException.class, () -> activities.loadEffectiveConfiguration(0L, null));
        verifyNoMoreInteractions(apiClient);
    }


    @Test
    void testLoadEffectiveConfiguration_ApiException() throws Exception {
        when(request(null)).thenThrow(new ApiException(404, "Device type not found"));

        RuntimeException ex =
                assertThrows(
                        RuntimeException.class, () -> activities.loadEffectiveConfiguration(1L, null));
        assertTrue(ex.getMessage().contains("Error loading configuration"));
    }

    @Test
    void testLoadEffectiveConfiguration_NullModelResponse() throws Exception {
        when(request(null)).thenReturn(null);

        assertThrows(
                IllegalStateException.class, () -> activities.loadEffectiveConfiguration(1L, null));
    }

    @Test
    void testLoadEffectiveConfiguration_ForbiddenOrganizationDoesNotFallback() throws Exception {
        when(request(42L)).thenThrow(new ApiException(403, "Forbidden"));

        RuntimeException ex =
                assertThrows(RuntimeException.class, () -> activities.loadEffectiveConfiguration(1L, 42L));
        assertTrue(ex.getCause() instanceof ApiException);
        verify(apiClient).invokeAPI(
                eq("/deviceTypes/1/effective-configuration"), eq("GET"),
                argThat(params -> params.size() == 1 && "organizationId".equals(params.get(0).getName())
                        && "42".equals(params.get(0).getValue())), isNull(),
                any(), any(), any(), eq("application/json"), isNull(),
                argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])), any());
        verifyNoMoreInteractions(apiClient);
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
                new ReconditionerActivitiesImpl(apiClient, null);
        assertNotNull(injectedActivities);
    }
}
