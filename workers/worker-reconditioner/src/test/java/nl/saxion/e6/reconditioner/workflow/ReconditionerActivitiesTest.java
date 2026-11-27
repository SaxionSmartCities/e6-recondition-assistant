package nl.saxion.e6.reconditioner.workflow;

import io.temporal.failure.ApplicationFailure;
import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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
        return apiClient.invokeAPI(eq("/configuration-payloads/42"), eq("GET"),
                argThat(List::isEmpty), isNull(), any(), any(), any(), any(), any(),
                argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])), any());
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
        verify(apiClient).invokeAPI(eq("/configuration-payloads/42"), eq("GET"),
                argThat(List::isEmpty), isNull(), any(), any(), any(), eq("application/json"), eq(""),
                argThat(auth -> auth.length == 1 && "Bearer-only".equals(auth[0])), any());
    }

    @Test
    void invalidIdNeverCallsApi() {
        assertThrows(IllegalArgumentException.class, () -> activities.loadConfigurationSnapshot(null));
        assertThrows(IllegalArgumentException.class, () -> activities.loadConfigurationSnapshot(0L));
        verifyNoInteractions(apiClient, mapper);
    }

    @Test
    void missingSnapshotDoesNotFallback() throws Exception {
        prepareClient();
        when(request()).thenThrow(new ApiException(404, "Not found"));
        ApplicationFailure failure = assertThrows(ApplicationFailure.class,
                () -> activities.loadConfigurationSnapshot(42L));
        assertTrue(failure.isNonRetryable());
        verify(apiClient, times(1)).invokeAPI(eq("/configuration-payloads/42"), eq("GET"),
                any(), isNull(), any(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(mapper);
    }

    @Test
    void nullSnapshotFailsAndTransientErrorsRemainRetryable() throws Exception {
        prepareClient();
        when(request()).thenReturn(null).thenThrow(new ApiException(503, "Unavailable"));
        assertTrue(assertThrows(ApplicationFailure.class,
                () -> activities.loadConfigurationSnapshot(42L)).isNonRetryable());
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> activities.loadConfigurationSnapshot(42L));
        assertInstanceOf(ApiException.class, failure.getCause());
        verifyNoInteractions(mapper);
    }

    @Test
    void otherActivitiesAndConstructors() {
        activities.recordAuditTrail("job", "step", "START", 1L, "{}");
        activities.storeMediaAssetReference("job", "step", "uri", "image/jpeg");
        assertNotNull(new ReconditionerActivitiesImpl());
        assertNotNull(new ReconditionerActivitiesImpl(apiClient, null));
    }
}
