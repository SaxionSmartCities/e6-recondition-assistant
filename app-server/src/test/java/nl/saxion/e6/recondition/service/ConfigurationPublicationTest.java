package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationPublicationTest {
  @Mock ConfigurationVersionDao versions;
  @Mock ConfigurationAuthorization authorization;
  @Mock PublicationImpactService impact;
  @InjectMocks ConfigurationWriteService service;
  ConfigurationVersion candidate;
  PublicationImpactService.Report report;

  @BeforeEach
  void setup() {
    var set = new ConfigurationSet(); set.setId(1L); set.setScopeType(ConfigSetScopeType.GLOBAL);
    candidate = new ConfigurationVersion(); candidate.setId(2L); candidate.setConfigurationSet(set);
    candidate.setStatus(ConfigVersionStateType.DRAFT);
    report = new PublicationImpactService.Report(2L, 0, List.of(), List.of(), List.of(), List.of(), List.of());
    when(versions.findForUpdate(2L)).thenReturn(Optional.of(candidate));
  }

  @Test
  void publishesAndRetiresPrevious() {
    var previous = new ConfigurationVersion(); previous.setStatus(ConfigVersionStateType.PUBLISHED);
    when(impact.calculate(2L)).thenReturn(report);
    when(versions.publishedBySet(1L)).thenReturn(List.of(previous));
    service.publish(1L, 2L, 0, report.fingerprint(), false);
    assertEquals(ConfigVersionStateType.RETIRED, previous.getStatus());
    assertEquals(ConfigVersionStateType.PUBLISHED, candidate.getStatus());
    assertNotNull(candidate.getPublishedAt());
    verify(versions).lockPublicationGate();
    verify(authorization).authorize(ConfigSetScopeType.GLOBAL, null);
  }

  @Test
  void staleFingerprintDoesNotPublish() {
    when(impact.calculate(2L)).thenReturn(report);
    var ex = assertThrows(PublicationConflictException.class, () -> service.publish(1L, 2L, 0, "stale", false));
    assertEquals(PublicationConflictException.Code.STALE_REPORT, ex.code());
    assertEquals(ConfigVersionStateType.DRAFT, candidate.getStatus());
    verify(versions, never()).flush();
  }

  @Test
  void gapRequiresExplicitConfirmation() {
    var gaps = new PublicationImpactService.Report(2L, 0, List.of(),
        List.of(new PublicationImpactService.Context(7L, 8L)), List.of(),
        List.of(new PublicationImpactService.Availability(7L, 8L, false)), List.of());
    when(impact.calculate(2L)).thenReturn(gaps);
    var ex = assertThrows(PublicationConflictException.class, () -> service.publish(1L, 2L, 0, gaps.fingerprint(), false));
    assertEquals(PublicationConflictException.Code.GAP_CONFIRMATION_REQUIRED, ex.code());
    assertEquals(ConfigVersionStateType.DRAFT, candidate.getStatus());
  }

  @Test
  void revisionMismatchFailsBeforeReview() {
    var ex = assertThrows(PublicationConflictException.class, () -> service.publish(1L, 2L, 1, report.fingerprint(), true));
    assertEquals(PublicationConflictException.Code.STALE_REPORT, ex.code());
    verifyNoInteractions(impact);
  }
}
