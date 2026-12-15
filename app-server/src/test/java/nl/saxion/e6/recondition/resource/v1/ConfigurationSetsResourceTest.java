package nl.saxion.e6.recondition.resource.v1;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ClientErrorException;
import nl.saxion.e6.recondition.api.v1.model.ConfigSetScope;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSetWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.CreateConfigurationSetRequest;
import nl.saxion.e6.recondition.api.v1.model.CreateDraftVersionRequest;
import nl.saxion.e6.recondition.api.v1.model.DraftVersionWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.UpdateConfigurationSetRequest;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.mapping.ConfigurationSetWriteMapper;
import nl.saxion.e6.recondition.service.dto.ConfigurationSetWriteResult;
import nl.saxion.e6.recondition.service.dto.DraftVersionWriteResult;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigurationSetsResourceTest {

    @Mock
    private ConfigurationWriteService configurationWriteService;
    @Mock
    private ConfigurationSetWriteMapper mapper;
    @InjectMocks
    private ConfigurationSetsResource resource;

    @Test
    void deleteDraftVersionValidatesIdsAndDelegates() {
        assertEquals(400, resource.deleteConfigurationSetDraftVersion(null, 2L).getStatus());
        assertEquals(400, resource.deleteConfigurationSetDraftVersion(0L, 2L).getStatus());
        assertEquals(400, resource.deleteConfigurationSetDraftVersion(-1L, 2L).getStatus());
        assertEquals(400, resource.deleteConfigurationSetDraftVersion(1L, null).getStatus());
        assertEquals(400, resource.deleteConfigurationSetDraftVersion(1L, 0L).getStatus());
        assertEquals(400, resource.deleteConfigurationSetDraftVersion(1L, -1L).getStatus());
        verifyNoInteractions(configurationWriteService);

        Response response = resource.deleteConfigurationSetDraftVersion(1L, 2L);
        assertEquals(204, response.getStatus());
        verify(configurationWriteService).deleteDraft(1L, 2L);
    }

    @Test
    void testCreateConfigurationSet_Success() {
        CreateConfigurationSetRequest request = createRequest(1L, 2L, ConfigSetScope.ORGANIZATION, "Set");
        ConfigurationSetWriteResult result = new ConfigurationSetWriteResult(3L, "Set", 0L);
        ConfigurationSetWriteResponse mapped = new ConfigurationSetWriteResponse();
        when(configurationWriteService.createConfigurationSet(1L, null, 2L, ConfigSetScopeType.ORGANIZATION, "Set"))
                .thenReturn(result);
        when(mapper.map(result)).thenReturn(mapped);

        Response response = resource.createConfigurationSet(request);

        assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
        assertEquals(mapped, response.getEntity());
        verify(configurationWriteService).createConfigurationSet(1L, null, 2L, ConfigSetScopeType.ORGANIZATION, "Set");
        verify(mapper).map(result);
    }

    @Test
    void createsFamilySet() {
        var request = createRequest(null, null, ConfigSetScope.GLOBAL, "Family").deviceFamilyId(2L);
        var result = new ConfigurationSetWriteResult(3L, "Family", 0L);
        when(configurationWriteService.createConfigurationSet(null, 2L, null, ConfigSetScopeType.GLOBAL, "Family")).thenReturn(result);
        when(mapper.map(result)).thenReturn(new ConfigurationSetWriteResponse());
        assertEquals(201, resource.createConfigurationSet(request).getStatus());
        verify(configurationWriteService).createConfigurationSet(null, 2L, null, ConfigSetScopeType.GLOBAL, "Family");
    }

    @Test
    void testCreateConfigurationSet_GlobalWithoutOrganization() {
        CreateConfigurationSetRequest request = createRequest(1L, null, ConfigSetScope.GLOBAL, "Set");
        ConfigurationSetWriteResult result = new ConfigurationSetWriteResult(3L, "Set", 0L);
        ConfigurationSetWriteResponse mapped = new ConfigurationSetWriteResponse();
        when(configurationWriteService.createConfigurationSet(1L, null, null, ConfigSetScopeType.GLOBAL, "Set"))
                .thenReturn(result);
        when(mapper.map(result)).thenReturn(mapped);

        Response response = resource.createConfigurationSet(request);

        assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
        assertEquals(mapped, response.getEntity());
        verify(configurationWriteService).createConfigurationSet(1L, null, null, ConfigSetScopeType.GLOBAL, "Set");
    }

    @ParameterizedTest
    @MethodSource("invalidCreateRequests")
    void testCreateConfigurationSet_InvalidInput(CreateConfigurationSetRequest request) {
        Response response = resource.createConfigurationSet(request);

        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        verifyNoInteractions(configurationWriteService, mapper);
    }

    private static Stream<Arguments> invalidCreateRequests() {
        return Stream.of(
                Arguments.of((CreateConfigurationSetRequest) null),
                Arguments.of(createRequest(null, null, ConfigSetScope.GLOBAL, "Set")),
                Arguments.of(createRequest(1L, null, ConfigSetScope.GLOBAL, "Set").deviceFamilyId(2L)),
                Arguments.of(createRequest(0L, null, ConfigSetScope.GLOBAL, "Set")),
                Arguments.of(createRequest(-1L, null, ConfigSetScope.GLOBAL, "Set")),
                Arguments.of(createRequest(1L, null, null, "Set")),
                Arguments.of(createRequest(1L, null, ConfigSetScope.GLOBAL, null)),
                Arguments.of(createRequest(1L, null, ConfigSetScope.GLOBAL, "")),
                Arguments.of(createRequest(1L, null, ConfigSetScope.GLOBAL, "  \t")),
                Arguments.of(createRequest(1L, 0L, ConfigSetScope.ORGANIZATION, "Set")),
                Arguments.of(createRequest(1L, -1L, ConfigSetScope.ORGANIZATION, "Set")));
    }

    @Test
    void testUpdateConfigurationSet_Success() {
        UpdateConfigurationSetRequest request = updateRequest("Updated", 0L);
        ConfigurationSetWriteResult result = new ConfigurationSetWriteResult(3L, "Updated", 1L);
        ConfigurationSetWriteResponse mapped = new ConfigurationSetWriteResponse();
        when(configurationWriteService.updateConfigurationSet(3L, "Updated", 0L)).thenReturn(result);
        when(mapper.map(result)).thenReturn(mapped);

        Response response = resource.updateConfigurationSet(3L, request);

        assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
        assertEquals(mapped, response.getEntity());
        verify(configurationWriteService).updateConfigurationSet(3L, "Updated", 0L);
        verify(mapper).map(result);
    }

    @ParameterizedTest
    @MethodSource("invalidUpdateRequests")
    void testUpdateConfigurationSet_InvalidInput(Long setId, UpdateConfigurationSetRequest request) {
        Response response = resource.updateConfigurationSet(setId, request);

        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        verifyNoInteractions(configurationWriteService, mapper);
    }

    private static Stream<Arguments> invalidUpdateRequests() {
        return Stream.of(
                Arguments.of(null, updateRequest("Set", 0L)),
                Arguments.of(0L, updateRequest("Set", 0L)),
                Arguments.of(-1L, updateRequest("Set", 0L)),
                Arguments.of(1L, null),
                Arguments.of(1L, updateRequest(null, 0L)),
                Arguments.of(1L, updateRequest("", 0L)),
                Arguments.of(1L, updateRequest("  \t", 0L)),
                Arguments.of(1L, updateRequest("Set", null)),
                Arguments.of(1L, updateRequest("Set", -1L)));
    }

    @ParameterizedTest
    @MethodSource("draftRequests")
    void testCreateDraftVersion_Success(CreateDraftVersionRequest request, Long sourceId) {
        DraftVersionWriteResult result = new DraftVersionWriteResult(7L, 3);
        DraftVersionWriteResponse mapped = Mappers.getMapper(ConfigurationSetWriteMapper.class).map(result);
        when(configurationWriteService.createDraft(1L, sourceId)).thenReturn(result);
        when(mapper.map(result)).thenReturn(mapped);

        Response response = resource.createDraftVersion(1L, request);

        assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
        assertEquals(mapped, response.getEntity());
        assertEquals(7L, mapped.getId());
        assertEquals(3, mapped.getVersionNumber());
        verify(configurationWriteService).createDraft(1L, sourceId);
        verify(mapper).map(result);
    }

    private static Stream<Arguments> draftRequests() {
        return Stream.of(
                Arguments.of(null, null),
                Arguments.of(draftRequest(null), null),
                Arguments.of(draftRequest(5L), 5L));
    }

    @ParameterizedTest
    @MethodSource("invalidDraftRequests")
    void testCreateDraftVersion_InvalidInput(Long setId, CreateDraftVersionRequest request) {
        Response response = resource.createDraftVersion(setId, request);

        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        verifyNoInteractions(configurationWriteService, mapper);
    }

    private static Stream<Arguments> invalidDraftRequests() {
        return Stream.of(
                Arguments.of(null, null),
                Arguments.of(0L, null),
                Arguments.of(-1L, null),
                Arguments.of(1L, draftRequest(0L)),
                Arguments.of(1L, draftRequest(-1L)));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {400, 403, 404, 409})
    void testCreateDraftVersion_PropagatesServiceFailure(int status) {
        ClientErrorException failure = new ClientErrorException(status);
        when(configurationWriteService.createDraft(1L, 5L)).thenThrow(failure);

        ClientErrorException actual = assertThrows(ClientErrorException.class,
                () -> resource.createDraftVersion(1L, draftRequest(5L)));

        assertEquals(status, actual.getResponse().getStatus());
        verifyNoInteractions(mapper);
    }

    private static CreateDraftVersionRequest draftRequest(Long sourceVersionId) {
        CreateDraftVersionRequest request = new CreateDraftVersionRequest();
        request.setSourceVersionId(sourceVersionId);
        return request;
    }

    private static CreateConfigurationSetRequest createRequest(
            Long deviceTypeId, Long organizationId, ConfigSetScope scope, String displayName) {
        CreateConfigurationSetRequest request = new CreateConfigurationSetRequest();
        request.setDeviceTypeId(deviceTypeId);
        request.setOrganizationId(organizationId);
        request.setScopeType(scope);
        request.setDisplayName(displayName);
        return request;
    }

    private static UpdateConfigurationSetRequest updateRequest(String displayName, Long recordVersion) {
        UpdateConfigurationSetRequest request = new UpdateConfigurationSetRequest();
        request.setDisplayName(displayName);
        request.setRecordVersion(recordVersion);
        return request;
    }
}