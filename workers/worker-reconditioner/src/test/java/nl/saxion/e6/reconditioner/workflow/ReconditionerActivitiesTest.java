package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;
import io.temporal.activity.ActivityInfo;
import io.temporal.failure.ApplicationFailure;
import java.util.ArrayList;
import java.util.List;
import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReconditionerActivitiesTest {
  @Mock private ApiClient apiClient;
  @Mock private WorkflowConfigMapper mapper;
  private ReconditionerActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new ReconditionerActivitiesImpl(apiClient, mapper);
  }

  private ConfigurationVersion request() throws ApiException {
    return apiClient.invokeAPI(
        eq("/configuration-payloads/42"),
        eq("GET"),
        argThat(List::isEmpty),
        isNull(),
        any(),
        any(),
        any(),
        any(),
        any(),
        argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])),
        any());
  }

  private void prepareClient() {
    when(apiClient.escapeString("42")).thenReturn("42");
    when(apiClient.selectHeaderAccept(any())).thenReturn("application/json");
    when(apiClient.selectHeaderContentType(any())).thenReturn("");
  }

  @Test
  void loadsSnapshotThroughAuthenticatedGeneratedClientAndMapper() throws Exception {
    prepareClient();
    ConfigurationVersion model = new ConfigurationVersion();
    WorkflowConfig expected = new WorkflowConfig(1L, 1, "1.0", List.of());
    when(request()).thenReturn(model);
    when(mapper.toWorkflowConfig(model)).thenReturn(expected);
    assertEquals(expected, activities.loadConfigurationSnapshot(42L));
    verify(mapper).toWorkflowConfig(model);
    verify(apiClient)
        .invokeAPI(
            eq("/configuration-payloads/42"),
            eq("GET"),
            argThat(List::isEmpty),
            isNull(),
            any(),
            any(),
            any(),
            eq("application/json"),
            eq(""),
            argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])),
            any());
  }

  @Test
  void invalidIdNeverCallsApi() {
    assertTrue(
        assertThrows(ApplicationFailure.class, () -> activities.loadConfigurationSnapshot(null))
            .isNonRetryable());
    assertTrue(
        assertThrows(ApplicationFailure.class, () -> activities.loadConfigurationSnapshot(0L))
            .isNonRetryable());
    verifyNoInteractions(apiClient, mapper);
  }

  @Test
  void missingSnapshotDoesNotFallback() throws Exception {
    prepareClient();
    when(request()).thenThrow(new ApiException(404, "Not found"));
    ApplicationFailure failure =
        assertThrows(ApplicationFailure.class, () -> activities.loadConfigurationSnapshot(42L));
    assertTrue(failure.isNonRetryable());
    verify(apiClient, times(1))
        .invokeAPI(
            eq("/configuration-payloads/42"),
            eq("GET"),
            any(),
            isNull(),
            any(),
            any(),
            any(),
            any(),
            any(),
            any(),
            any());
    verifyNoInteractions(mapper);
  }

  @Test
  void nullSnapshotFailsAndTransientErrorsRemainRetryable() throws Exception {
    prepareClient();
    when(request()).thenReturn(null).thenThrow(new ApiException(503, "Unavailable"));
    assertTrue(
        assertThrows(ApplicationFailure.class, () -> activities.loadConfigurationSnapshot(42L))
            .isNonRetryable());
    RuntimeException failure =
        assertThrows(RuntimeException.class, () -> activities.loadConfigurationSnapshot(42L));
    assertInstanceOf(ApiException.class, failure.getCause());
    verifyNoInteractions(mapper);
  }

  @Test
  void invalidSnapshotIsNonRetryableAndIdentifiesPayload() throws Exception {
    prepareClient();
    ConfigurationVersion model = new ConfigurationVersion();
    when(request()).thenReturn(model);
    when(mapper.toWorkflowConfig(model)).thenThrow(new IllegalArgumentException("bad rule"));
    ApplicationFailure failure =
        assertThrows(ApplicationFailure.class, () -> activities.loadConfigurationSnapshot(42L));
    assertTrue(failure.isNonRetryable());
    assertEquals("InvalidConfiguration", failure.getType());
    assertTrue(failure.getOriginalMessage().contains("42"));
    assertTrue(failure.getOriginalMessage().contains("bad rule"));
  }

  @Test
  void otherActivitiesAndConstructors() {
    activities.storeMediaAssetReference("job", "step", "uri", "image/jpeg");
    assertNotNull(new ReconditionerActivitiesImpl());
    assertNotNull(new ReconditionerActivitiesImpl(apiClient, null));
  }

  @Test
  void auditUsesStableExecutionIdentityAndWorkerClient() throws Exception {
    ActivityExecutionContext context = mock(ActivityExecutionContext.class);
    ActivityInfo info = mock(ActivityInfo.class);
    when(context.getInfo()).thenReturn(info);
    when(info.getWorkflowId()).thenReturn("workflow");
    when(info.getRunId()).thenReturn("run-1", "run-1", "run-2");
    when(info.getActivityId()).thenReturn("activity-1");
    when(apiClient.escapeString("job/1")).thenReturn("job%2F1");
    List<Object> bodies = new ArrayList<>();
    when(apiClient.invokeAPI(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              bodies.add(invocation.getArgument(3));
              return null;
            });
    try (MockedStatic<Activity> activity = mockStatic(Activity.class)) {
      activity.when(Activity::getExecutionContext).thenReturn(context);
      for (int i = 0; i < 3; i++) {
        activities.recordAuditTrail("job/1", "step\"1", "START", 123L, "{broken\"}");
      }
    }
    ObjectMapper json = new ObjectMapper();
    var first = json.valueToTree(bodies.get(0));
    var second = json.valueToTree(bodies.get(1));
    var third = json.valueToTree(bodies.get(2));
    assertEquals(first, second);
    assertNotEquals(first.get("eventId"), third.get("eventId"));
    assertEquals("START", first.get("eventType").asText());
    var detail = json.readTree(first.get("detail").asText());
    assertEquals("step\"1", detail.get("stepKey").asText());
    assertEquals("{broken\"}", detail.get("detailsJson").asText());
    assertFalse(detail.has("userId"));
    verify(apiClient, times(3))
        .invokeAPI(
            eq("/jobs/job%2F1/audit-events"),
            eq("POST"),
            any(),
            any(),
            any(),
            any(),
            any(),
            eq("application/json"),
            eq("application/json"),
            argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])),
            isNull());
  }

  @Test
  void auditServerFailureDoesNotSucceed() throws Exception {
    ActivityExecutionContext context = mock(ActivityExecutionContext.class);
    ActivityInfo info = mock(ActivityInfo.class);
    when(context.getInfo()).thenReturn(info);
    when(info.getWorkflowId()).thenReturn("workflow");
    when(info.getRunId()).thenReturn("run");
    when(info.getActivityId()).thenReturn("activity");
    when(apiClient.escapeString("job")).thenReturn("job");
    when(apiClient.invokeAPI(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
        .thenThrow(new ApiException(503, "Unavailable"));
    try (MockedStatic<Activity> activity = mockStatic(Activity.class)) {
      activity.when(Activity::getExecutionContext).thenReturn(context);
      RuntimeException failure =
          assertThrows(
              RuntimeException.class,
              () -> activities.recordAuditTrail("job", null, "START", null, "{}"));
      assertInstanceOf(ApiException.class, failure.getCause());
    }
  }
}
