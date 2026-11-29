package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.Invocation;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReconditionerActivitiesTest {

  @Mock private Client httpClient;
  @Mock private WebTarget webTarget;
  @Mock private Invocation.Builder builder;
  @Mock private Response response;

  private ReconditionerActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities =
        new ReconditionerActivitiesImpl(
            httpClient, new com.fasterxml.jackson.databind.ObjectMapper(), "http://test-server/api/v1");
  }

  @Test
  void testLoadEffectiveConfiguration_Success() {
    String jsonPayload =
        """
        {
          "id": 101,
          "versionNumber": 2,
          "schemaVersion": "1.1.0",
          "configurationSections": [
            {
              "sortOrder": 2,
              "required": true,
              "sectionDefinition": {
                "sectionKey": "safety-gate",
                "displayName": "Safety Gate",
                "ruleType": "SAFETY_GATE"
              },
              "rules": [
                {
                  "ruleKey": "sg-battery",
                  "ruleType": "SAFETY_GATE",
                  "displayName": "Check battery swelling",
                  "description": "Inspect battery for any physical swelling",
                  "metadata": {
                    "risk_action": "HARD_STOP"
                  }
                }
              ]
            },
            {
              "sortOrder": 1,
              "required": true,
              "sectionDefinition": {
                "sectionKey": "initial-evidence",
                "displayName": "Intake Photo",
                "ruleType": "PHOTO"
              },
              "rules": []
            }
          ]
        }
        """;

    when(httpClient.target(anyString())).thenReturn(webTarget);
    when(webTarget.request(any(MediaType.class))).thenReturn(builder);
    when(builder.get()).thenReturn(response);
    when(response.getStatus()).thenReturn(200);
    when(response.readEntity(String.class)).thenReturn(jsonPayload);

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

    verify(httpClient).target("http://test-server/api/v1/devices/1/effective-configuration");
  }

  @Test
  void testLoadEffectiveConfiguration_NullDeviceTypeId() {
    assertThrows(
        IllegalArgumentException.class, () -> activities.loadEffectiveConfiguration(null, null));
  }

  @Test
  void testLoadEffectiveConfiguration_HttpError() {
    when(httpClient.target(anyString())).thenReturn(webTarget);
    when(webTarget.request(any(MediaType.class))).thenReturn(builder);
    when(builder.get()).thenReturn(response);
    when(response.getStatus()).thenReturn(404);
    when(response.readEntity(String.class)).thenReturn("Not Found");

    assertThrows(
        RuntimeException.class, () -> activities.loadEffectiveConfiguration(999L, null));
  }

  @Test
  void testLoadEffectiveConfiguration_InvalidJson() {
    when(httpClient.target(anyString())).thenReturn(webTarget);
    when(webTarget.request(any(MediaType.class))).thenReturn(builder);
    when(builder.get()).thenReturn(response);
    when(response.getStatus()).thenReturn(200);
    when(response.readEntity(String.class)).thenReturn("{ invalid json ");

    assertThrows(
        RuntimeException.class, () -> activities.loadEffectiveConfiguration(1L, null));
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

    ReconditionerActivitiesImpl injectedActivities = new ReconditionerActivitiesImpl(httpClient);
    assertNotNull(injectedActivities);
  }
}
