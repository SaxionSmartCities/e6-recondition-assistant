package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;

import java.util.Arrays;
import java.util.List;
import java.math.BigDecimal;
import java.util.stream.Stream;

import nl.saxion.e6.recondition.api.v1.model.CreateSectionRequest;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSectionRuleWrite;
import nl.saxion.e6.recondition.api.v1.model.OverrideMode;
import nl.saxion.e6.recondition.api.v1.model.SectionWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.UpdateSectionRequest;
import nl.saxion.e6.recondition.api.v1.model.UpdateVersionSettingsRequest;
import nl.saxion.e6.recondition.api.v1.model.VersionSettingsWriteResponse;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.mapping.SectionWriteMapper;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import nl.saxion.e6.recondition.service.dto.SectionWriteResult;
import nl.saxion.e6.recondition.service.dto.DraftVersionWriteResult;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import nl.saxion.e6.recondition.service.ConfigurationReadService;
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
class ConfigurationVersionsResourceTest {
    @Mock
    private ConfigurationWriteService service;
    @Mock
    private ConfigurationReadService readService;
    @Spy
    private SectionWriteMapper mapper = Mappers.getMapper(SectionWriteMapper.class);
    @InjectMocks
    private ConfigurationVersionsResource resource;

    @Test
    void deleteConfigurationVersionValidatesIdAndDelegates() {
        assertEquals(400, resource.deleteConfigurationVersion(null).getStatus());
        assertEquals(400, resource.deleteConfigurationVersion(0L).getStatus());
        assertEquals(400, resource.deleteConfigurationVersion(-1L).getStatus());
        verifyNoInteractions(service);

        Response response = resource.deleteConfigurationVersion(1L);
        assertEquals(204, response.getStatus());
        verify(service).deleteDraft(1L);
    }

    @Test
    void deleteSectionValidatesIdsAndDelegates() {
        assertEquals(400, resource.deleteSection(null, 1L).getStatus());
        assertEquals(400, resource.deleteSection(0L, 1L).getStatus());
        assertEquals(400, resource.deleteSection(-1L, 1L).getStatus());
        assertEquals(400, resource.deleteSection(1L, null).getStatus());
        assertEquals(400, resource.deleteSection(1L, 0L).getStatus());
        assertEquals(400, resource.deleteSection(1L, -1L).getStatus());
        verifyNoInteractions(service);

        Response response = resource.deleteSection(1L, 2L);
        assertEquals(204, response.getStatus());
        verify(service).deleteSection(1L, 2L);
    }

    @Test
    void settingsUpdateRejectsInvalidIdAndRevisionWithoutDelegating() {
        var valid = new UpdateVersionSettingsRequest().recordVersion(0).familyOnlyStart(false);
        assertEquals(400, resource.updateConfigurationVersionSettings(null, valid).getStatus());
        assertEquals(400, resource.updateConfigurationVersionSettings(0L, valid).getStatus());
        assertEquals(400, resource.updateConfigurationVersionSettings(1L, null).getStatus());
        assertEquals(400, resource.updateConfigurationVersionSettings(1L, new UpdateVersionSettingsRequest()).getStatus());
        assertEquals(400, resource.updateConfigurationVersionSettings(1L, new UpdateVersionSettingsRequest().recordVersion(-1)).getStatus());
        verifyNoInteractions(service, readService);
    }

    @Test
    void settingsUpdateDelegatesNullableFlagsAndReturnsRevision() {
        when(service.updateVersionSettings(1L, 2, false, null)).thenReturn(new DraftVersionWriteResult(1L, 4, 3));
        Response response = resource.updateConfigurationVersionSettings(1L,
                new UpdateVersionSettingsRequest().recordVersion(2).familyOnlyStart(false));
        assertEquals(200, response.getStatus());
        var entity = (VersionSettingsWriteResponse) response.getEntity();
        assertEquals(1L, entity.getId());
        assertEquals(3, entity.getRecordVersion());
        verify(service).updateVersionSettings(1L, 2, false, null);
    }

    @Test
    void settingsUpdateDelegatesTypeSetting() {
        when(service.updateVersionSettings(1L, 0, null, true)).thenReturn(new DraftVersionWriteResult(1L, 1, 1));
        assertEquals(200, resource.updateConfigurationVersionSettings(1L,
                new UpdateVersionSettingsRequest().recordVersion(0).typeUsesFamily(true)).getStatus());
        verify(service).updateVersionSettings(1L, 0, null, true);
    }

    @Test
    void settingsUpdatePropagatesServiceConflict() {
        when(service.updateVersionSettings(1L, 2, null, false))
                .thenThrow(new ClientErrorException(409));
        var request = new UpdateVersionSettingsRequest().recordVersion(2).typeUsesFamily(false);
        assertEquals(409, assertThrows(ClientErrorException.class,
                () -> resource.updateConfigurationVersionSettings(1L, request)).getResponse().getStatus());
    }

    @Test
    void publicationImpactRejectsInvalidId() {
        assertEquals(400, resource.getPublicationImpact(0L).getStatus());
        verifyNoInteractions(service, readService);
    }

    @Test
    void catalogValidatesIdAndDelegates() {
        assertEquals(400, resource.listConfigurationVersionSectionDefinitions(null).getStatus());
        assertEquals(400, resource.listConfigurationVersionSectionDefinitions(0L).getStatus());
        verifyNoInteractions(readService);
        when(readService.listSectionDefinitions(1L)).thenReturn(List.of());
        Response response = resource.listConfigurationVersionSectionDefinitions(1L);
        assertEquals(200, response.getStatus());
        assertEquals(List.of(), response.getEntity());
        verify(readService).listSectionDefinitions(1L);
    }

    @Test
    void createPreservesOrderAndMapsResult() {
        var expected = new SectionWriteRequest("safety", OverrideModeType.MERGE, false, 4, List.of(9L, 3L), null);
        when(service.createSection(1L, expected)).thenReturn(new SectionWriteResult(7L, 0));

        Response response = resource.createSection(1L, createRequest(List.of(9L, 3L)));

        assertEquals(201, response.getStatus());
        var entity = (SectionWriteResponse) response.getEntity();
        assertEquals(7L, entity.getId());
        assertEquals(0, entity.getRecordVersion());
        verify(service).createSection(1L, expected);
    }

    @Test
    void weightedLinksMapZeroAndFalse() {
        var request = createRequest(null);
        request.setRuleLinks(List.of(new ConfigurationSectionRuleWrite().ruleId(9L).scoreWeight(BigDecimal.ZERO)));
        request.setScoreLowerCutoff(BigDecimal.ZERO);
        request.setScoreUpperCutoff(BigDecimal.TEN);
        request.setScrapOnAllScoredRulesFail(false);
        var mapped = mapper.map(request);
        assertEquals(BigDecimal.ZERO, mapped.ruleLinks().getFirst().scoreWeight());
        assertEquals(BigDecimal.ZERO, mapped.scoreLowerCutoff());
        assertEquals(false, mapped.scrapOnAllScoredRulesFail());
        when(service.createSection(1L, mapped)).thenReturn(new SectionWriteResult(7L, 0));
        assertEquals(201, resource.createSection(1L, request).getStatus());
    }

    @Test
    void updateMapsCutoffReset() {
        var request = updateRequest(2);
        request.setResetScoreCutoffs(true);
        var mapped = mapper.map(request);
        assertEquals(true, mapped.resetScoreCutoffs());
        when(service.updateSection(1L, 7L, mapped)).thenReturn(new SectionWriteResult(7L, 3));
        assertEquals(200, resource.updateSection(1L, 7L, request).getStatus());
    }

    @Test
    void updatePassesTokenAndEmptyRules() {
        var expected = new SectionWriteRequest("safety", OverrideModeType.MERGE, false, 4, List.of(), 2);
        when(service.updateSection(1L, 7L, expected)).thenReturn(new SectionWriteResult(7L, 3));

        Response response = resource.updateSection(1L, 7L, updateRequest(2));

        assertEquals(200, response.getStatus());
        var entity = (SectionWriteResponse) response.getEntity();
        assertEquals(7L, entity.getId());
        assertEquals(3, entity.getRecordVersion());
        verify(service).updateSection(1L, 7L, expected);
    }

    @ParameterizedTest
    @MethodSource("invalidCreates")
    void invalidCreateIsRejected(Long versionId, CreateSectionRequest request) {
        assertEquals(400, resource.createSection(versionId, request).getStatus());
        verifyNoInteractions(service);
    }

    private static Stream<Arguments> invalidCreates() {
        var missingKey = createRequest(List.of());
        missingKey.setSectionDefinitionKey(" ");
        var missingMode = createRequest(List.of());
        missingMode.setOverrideMode(null);
        var missingRequired = createRequest(List.of());
        missingRequired.setRequired(null);
        var missingOrder = createRequest(List.of());
        missingOrder.setSortOrder(null);
        return Stream.of(
                Arguments.of(null, createRequest(List.of())),
                Arguments.of(0L, createRequest(List.of())),
                Arguments.of(1L, null),
                Arguments.of(1L, missingKey),
                Arguments.of(1L, missingMode),
                Arguments.of(1L, missingRequired),
                Arguments.of(1L, missingOrder),
                Arguments.of(1L, createRequest(null)),
                Arguments.of(1L, createRequest(Arrays.asList(1L, null))),
                Arguments.of(1L, createRequest(List.of(0L))),
                Arguments.of(1L, createRequest(List.of(1L, 1L))));
    }

    @ParameterizedTest
    @MethodSource("invalidUpdates")
    void invalidUpdateIsRejected(Long versionId, Long sectionId, UpdateSectionRequest request) {
        assertEquals(400, resource.updateSection(versionId, sectionId, request).getStatus());
        verifyNoInteractions(service);
    }

    private static Stream<Arguments> invalidUpdates() {
        var invalidRules = updateRequest(0);
        invalidRules.setRuleIds(List.of(2L, 2L));
        return Stream.of(
                Arguments.of(0L, 1L, updateRequest(0)),
                Arguments.of(1L, null, updateRequest(0)),
                Arguments.of(1L, 0L, updateRequest(0)),
                Arguments.of(1L, 1L, null),
                Arguments.of(1L, 1L, updateRequest(null)),
                Arguments.of(1L, 1L, updateRequest(-1)),
                Arguments.of(1L, 1L, invalidRules));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404, 409})
    void propagatesServiceFailures(int status) {
        var expected = new SectionWriteRequest("safety", OverrideModeType.MERGE, false, 4, List.of(), 2);
        when(service.updateSection(1L, 7L, expected)).thenThrow(new ClientErrorException(status));
        var failure = assertThrows(ClientErrorException.class, () -> resource.updateSection(1L, 7L, updateRequest(2)));
        assertEquals(status, failure.getResponse().getStatus());
    }

    private static CreateSectionRequest createRequest(List<Long> ids) {
        var request = new CreateSectionRequest();
        request.setSectionDefinitionKey("safety");
        request.setOverrideMode(OverrideMode.MERGE);
        request.setRequired(false);
        request.setSortOrder(4);
        request.setRuleIds(ids);
        return request;
    }

    private static UpdateSectionRequest updateRequest(Integer version) {
        var request = new UpdateSectionRequest();
        request.setSectionDefinitionKey("safety");
        request.setOverrideMode(OverrideMode.MERGE);
        request.setRequired(false);
        request.setSortOrder(4);
        request.setRuleIds(List.of());
        request.setRecordVersion(version);
        return request;
    }
}