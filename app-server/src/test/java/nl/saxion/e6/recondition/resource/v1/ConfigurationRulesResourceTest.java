package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.ClientErrorException;
import java.util.stream.Stream;
import nl.saxion.e6.recondition.api.v1.model.CreateRuleRequest;
import nl.saxion.e6.recondition.api.v1.model.RuleType;
import nl.saxion.e6.recondition.api.v1.model.RuleWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.UpdateRuleRequest;
import nl.saxion.e6.recondition.mapping.RuleWriteMapper;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import nl.saxion.e6.recondition.service.dto.RuleWriteResult;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import nl.saxion.e6.recondition.service.ConfigurationWriteService.RuleExecutionSettings;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationRulesResourceTest {
    @Mock private ConfigurationWriteService service;
    @Spy private RuleWriteMapper mapper = Mappers.getMapper(RuleWriteMapper.class);
    @InjectMocks private ConfigurationVersionsResource resource;

    @Test
    void createMapsAllFieldsAndResult() {
        var expected = expected("cable", null);
        when(service.createRule(1L, expected, settings())).thenReturn(new RuleWriteResult(7L, 0));
        var response = resource.createRule(1L, createRequest());
        assertEquals(201, response.getStatus());
        var entity = (RuleWriteResponse) response.getEntity();
        assertEquals(7L, entity.getId());
        assertEquals(0, entity.getRecordVersion());
        verify(service).createRule(1L, expected, settings());
    }

    @Test
    void updatePreservesKeyAndPassesToken() {
        var expected = expected(null, 2);
        when(service.updateRule(1L, 7L, expected, settings())).thenReturn(new RuleWriteResult(7L, 3));
        var response = resource.updateRule(1L, 7L, updateRequest(2));
        assertEquals(200, response.getStatus());
        var entity = (RuleWriteResponse) response.getEntity();
        assertEquals(7L, entity.getId());
        assertEquals(3, entity.getRecordVersion());
        verify(service).updateRule(1L, 7L, expected, settings());
    }

    @Test
    void passesMessageAndResetToService() {
        var create = createRequest();
        create.setLockedOutcomeMessage("Contact support");
        var createSettings = new RuleExecutionSettings(true, null, null, PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME,
                "Contact support", false);
        when(service.createRule(1L, expected("cable", null), createSettings)).thenReturn(new RuleWriteResult(7L, 0));
        assertEquals(201, resource.createRule(1L, create).getStatus());

        var update = updateRequest(2);
        update.setResetLockedOutcomeMessage(true);
        var resetSettings = new RuleExecutionSettings(true, null, null, PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME,
                null, true);
        when(service.updateRule(1L, 7L, expected(null, 2), resetSettings)).thenReturn(new RuleWriteResult(8L, 0));
        assertEquals(200, resource.updateRule(1L, 7L, update).getStatus());
    }

    @ParameterizedTest
    @MethodSource("invalidCreates")
    void invalidCreateIsRejected(Long versionId, CreateRuleRequest request) {
        assertEquals(400, resource.createRule(versionId, request).getStatus());
        verifyNoInteractions(service);
    }

    private static Stream<Arguments> invalidCreates() {
        var key = createRequest(); key.setRuleKey(" ");
        var type = createRequest(); type.setRuleType(null);
        var name = createRequest(); name.setDisplayName(" ");
        var global = createRequest(); global.setGlobal(null);
        var family = createRequest(); family.setDeviceFamilyId(0L);
        return Stream.of(Arguments.of(null, createRequest()), Arguments.of(0L, createRequest()),
                Arguments.of(1L, null), Arguments.of(1L, key), Arguments.of(1L, type),
                Arguments.of(1L, name), Arguments.of(1L, global),
                Arguments.of(1L, family));
    }

    @ParameterizedTest
    @MethodSource("invalidUpdates")
    void invalidUpdateIsRejected(Long versionId, Long ruleId, UpdateRuleRequest request) {
        assertEquals(400, resource.updateRule(versionId, ruleId, request).getStatus());
        verifyNoInteractions(service);
    }

    private static Stream<Arguments> invalidUpdates() {
        var name = updateRequest(0); name.setDisplayName(null);
        return Stream.of(Arguments.of(0L, 1L, updateRequest(0)),
                Arguments.of(1L, null, updateRequest(0)), Arguments.of(1L, 0L, updateRequest(0)),
                Arguments.of(1L, 1L, null), Arguments.of(1L, 1L, updateRequest(null)),
                Arguments.of(1L, 1L, updateRequest(-1)), Arguments.of(1L, 1L, name));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404, 409})
    void propagatesServiceFailures(int status) {
        when(service.updateRule(1L, 7L, expected(null, 2), settings())).thenThrow(new ClientErrorException(status));
        var failure = assertThrows(ClientErrorException.class, () -> resource.updateRule(1L, 7L, updateRequest(2)));
        assertEquals(status, failure.getResponse().getStatus());
    }

    private static RuleWriteRequest expected(String key, Integer version) {
        return new RuleWriteRequest(key, nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE,
                "Cable", "Check", false, 4L, version);
    }

    private static RuleExecutionSettings settings() {
        return new RuleExecutionSettings(true, null, null, PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME);
    }

    private static CreateRuleRequest createRequest() {
        var request = new CreateRuleRequest();
        request.setRuleKey("cable");
        request.setRuleType(RuleType.SAFETY_GATE);
        request.setDisplayName("Cable");
        request.setDescription("Check");
        request.setGlobal(false);
        request.setDeviceFamilyId(4L);
        request.setLockJobOnUnacceptableOutcome(true);
        request.setPhotoRequired(CreateRuleRequest.PhotoRequiredEnum.ON_UNACCEPTABLE_OUTCOME);
        return request;
    }

    private static UpdateRuleRequest updateRequest(Integer version) {
        var request = new UpdateRuleRequest();
        request.setRuleType(RuleType.SAFETY_GATE);
        request.setDisplayName("Cable");
        request.setDescription("Check");
        request.setGlobal(false);
        request.setDeviceFamilyId(4L);
        request.setRecordVersion(version);
        request.setLockJobOnUnacceptableOutcome(true);
        request.setPhotoRequired(UpdateRuleRequest.PhotoRequiredEnum.ON_UNACCEPTABLE_OUTCOME);
        return request;
    }
}