package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.core.MediaType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.ConfigurationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigurationPayloadsResourceTest {
    @Mock
    private ConfigurationService configurationService;
    @Mock
    private SecurityIdentity securityIdentity;
    @InjectMocks
    private ConfigurationPayloadsResource resource;

    @Test
    void declaresOnlyAdministratorRole() throws Exception {
        var method = ConfigurationPayloadsResource.class.getMethod("getConfigurationPayload", Long.class);
        assertArrayEquals(new String[]{"administrator"}, method.getAnnotation(RolesAllowed.class).value());
    }

    @Test
    void workerReceivesExactStoredJson() throws Exception {
        String json = "{ \"workflowConfig\": {\"configurationVersionId\": null, \"versionNumber\": 1,"
                + " \"schemaVersion\": \"1\", \"sections\": [], \"sourceVersionIds\": [3]},\n"
                + " \"sourceConfigurations\": [{\"versionId\": 3, \"versionNumber\": 1, \"setId\": 2,"
                + " \"displayName\": \"café\", \"scope\": \"GLOBAL\"}], \"unknown\": [1, 2] }";
        ConfigurationPayload payload = new ConfigurationPayload();
        payload.setPayload(json);
        when(securityIdentity.isWorker()).thenReturn(true);
        when(configurationService.getConfigurationPayloadById(42L)).thenReturn(payload);
        var response = resource.getConfigurationPayload(42L);
        assertEquals(200, response.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_TYPE, response.getMediaType());
        assertEquals(json, response.getEntity());
        verify(configurationService).getConfigurationPayloadById(42L);
    }

    @Test
    void rejectsNonWorkersBeforeLookup() {
        when(securityIdentity.isAnonymous()).thenReturn(true, false);
        assertEquals(401, resource.getConfigurationPayload(42L).getStatus());
        assertEquals(403, resource.getConfigurationPayload(42L).getStatus());
        verifyNoInteractions(configurationService);
    }

    @Test
    void missingSnapshotReturns404() throws Exception {
        when(securityIdentity.isWorker()).thenReturn(true);
        when(configurationService.getConfigurationPayloadById(42L)).thenThrow(new NotFoundException("missing"));
        assertEquals(404, resource.getConfigurationPayload(42L).getStatus());
        verify(configurationService).getConfigurationPayloadById(42L);
    }
}