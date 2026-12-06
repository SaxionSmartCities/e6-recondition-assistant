package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.PublicationError;
import nl.saxion.e6.recondition.api.v1.model.PublicationImpactReport;
import nl.saxion.e6.recondition.api.v1.model.PublishConfigurationRequest;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import nl.saxion.e6.recondition.service.PublicationConflictException;
import nl.saxion.e6.recondition.service.PublicationImpactService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicationResourceTest {
    @Mock PublicationImpactService impact;
    @Mock ConfigurationWriteService write;
    @InjectMocks ConfigurationVersionsResource versions;
    @InjectMocks ConfigurationSetsResource sets;

    @Test
    void mapsReportAndDelegatesAuthorization() {
        var assignment = new PublicationImpactService.Assignment(4L, 5L, List.of());
        var conflict = new PublicationImpactService.Conflict(8L, ConfigSetScopeType.ORGANIZATION, 7L, List.of(1L, 2L));
        var report = new PublicationImpactService.Report(3L, 2,
                List.of(new PublicationImpactService.LayerChange(8L, ConfigSetScopeType.ORGANIZATION, 7L,
                        assignment, new PublicationImpactService.Assignment(null, null, List.of()), true)),
                List.of(new PublicationImpactService.Context(8L, 7L)), List.of(conflict));
        when(impact.calculate(3L)).thenReturn(report);
        var result = (PublicationImpactReport) versions.getPublicationImpact(3L).getEntity();
        assertEquals(report.fingerprint(), result.getFingerprint());
        assertEquals(2, result.getCandidateRevision());
        assertEquals(4L, result.getChanges().getFirst().getBefore().getSetId());
        assertTrue(result.getChanges().getFirst().getLost());
        assertEquals(7L, result.getNewlyUnavailable().getFirst().getOrganizationId());
        assertEquals(List.of(1L, 2L), result.getConflicts().getFirst().getSetIds());
        when(impact.calculate(9L)).thenThrow(new ForbiddenException());
        assertThrows(ForbiddenException.class, () -> versions.getPublicationImpact(9L));
        assertEquals(400, versions.getPublicationImpact(0L).getStatus());
    }

    @Test
    void publishesOnlyWithCompleteRequest() {
        var request = new PublishConfigurationRequest().candidateRevision(2).fingerprint("hash").confirmGaps(false);
        assertEquals(204, sets.publishConfigurationVersion(1L, 3L, request).getStatus());
        verify(write).publish(1L, 3L, 2, "hash", false);
        request.setConfirmGaps(null);
        assertEquals(400, sets.publishConfigurationVersion(1L, 3L, request).getStatus());
        verifyNoMoreInteractions(write);
    }

    @Test
    void mapsStructuredConflictsAndPropagatesDenial() {
        var request = new PublishConfigurationRequest().candidateRevision(2).fingerprint("hash").confirmGaps(true);
        var conflict = new PublicationImpactService.Conflict(8L, ConfigSetScopeType.GLOBAL, null, List.of(1L, 2L));
        doThrow(new PublicationConflictException(PublicationConflictException.Code.AMBIGUOUS_ASSIGNMENTS,
                "Ambiguous assignments", List.of(conflict))).when(write).publish(1L, 3L, 2, "hash", true);
        var response = sets.publishConfigurationVersion(1L, 3L, request);
        assertEquals(409, response.getStatus());
        var error = (PublicationError) response.getEntity();
        assertEquals(PublicationError.CodeEnum.AMBIGUOUS_ASSIGNMENTS, error.getCode());
        assertEquals(List.of(1L, 2L), error.getConflicts().getFirst().getSetIds());
        doThrow(new ForbiddenException()).when(write).publish(2L, 3L, 2, "hash", true);
        assertThrows(ForbiddenException.class, () -> sets.publishConfigurationVersion(2L, 3L, request));
    }
}