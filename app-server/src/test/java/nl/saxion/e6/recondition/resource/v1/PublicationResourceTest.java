package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.ServiceUnavailableException;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.PublicationError;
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
    @Mock ConfigurationWriteService write;
    @Mock PublicationImpactService impact;
    @InjectMocks ConfigurationVersionsResource versions;
    @InjectMocks ConfigurationSetsResource sets;

    @Test
    void impactReturnsReviewAndRejectsInvalidIds() {
        when(impact.calculate(3L)).thenReturn(new PublicationImpactService.Report(3L, 0,
                List.of(), List.of(), List.of(), List.of(), List.of()));
        var response = versions.getPublicationImpact(3L);
        assertEquals(200, response.getStatus());
        assertNotNull(response.getEntity());
        assertEquals(400, versions.getPublicationImpact(0L).getStatus());
        assertEquals(400, versions.getPublicationImpact(null).getStatus());
        verifyNoInteractions(write);
    }

    @Test
    void publicationFailsClosedAndRejectsIncompleteRequest() {
        var request = new PublishConfigurationRequest().candidateRevision(2).fingerprint("hash").confirmGaps(false);
        doThrow(new ServiceUnavailableException()).when(write).publish(1L, 3L, 2, "hash", false);
        assertThrows(ServiceUnavailableException.class, () -> sets.publishConfigurationVersion(1L, 3L, request));
        verify(write).publish(1L, 3L, 2, "hash", false);
        request.setConfirmGaps(null);
        assertEquals(400, sets.publishConfigurationVersion(1L, 3L, request).getStatus());
        verifyNoMoreInteractions(write);
    }

    @Test
    void mapsStructuredConflictsAndPropagatesDenial() {
        var request = new PublishConfigurationRequest().candidateRevision(2).fingerprint("hash").confirmGaps(true);
        var conflict = new PublicationImpactService.Conflict(8L, PublicationImpactService.Layer.FAMILY, null, List.of(1L, 2L));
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