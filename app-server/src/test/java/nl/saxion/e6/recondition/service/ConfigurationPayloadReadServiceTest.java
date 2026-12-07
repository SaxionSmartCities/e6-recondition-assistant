package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.JobDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigurationPayloadReadServiceTest {
  private final ConfigurationPayloadReadService service = new ConfigurationPayloadReadService();
  private final User user = new User();

  @BeforeEach void setup() {
    service.authorization = mock(JobAuthorization.class);
    service.jobs = mock(JobDao.class);
    service.configurations = mock(ConfigurationService.class);
    var org = new Organization(); org.setId(10L); user.setOrganization(org);
    when(service.authorization.access(false)).thenReturn(user);
  }

  @Test void memberReadsAssociatedPayloadWithoutOwnershipCheck() throws Exception {
    var payload = new ConfigurationPayload();
    when(service.jobs.hasPayloadInOrganization(42, 10)).thenReturn(true);
    when(service.configurations.getConfigurationPayloadById(42L)).thenReturn(payload);
    assertSame(payload, service.read(42L));
  }

  @Test void inaccessibleAndMissingReturnNotFound() throws Exception {
    assertThrows(NotFoundException.class, () -> service.read(42L));
    verifyNoInteractions(service.configurations);
    when(service.jobs.hasPayloadInOrganization(43, 10)).thenReturn(true);
    when(service.configurations.getConfigurationPayloadById(43L)).thenThrow(new NotFoundException("missing"));
    assertThrows(NotFoundException.class, () -> service.read(43L));
  }

  @Test void verifiedAdministratorReadsAcrossOrganizations() throws Exception {
    var payload = new ConfigurationPayload();
    when(service.authorization.hasVerifiedRole(user, "administrator")).thenReturn(true);
    when(service.configurations.getConfigurationPayloadById(42L)).thenReturn(payload);
    assertSame(payload, service.read(42L));
    verifyNoInteractions(service.jobs);
  }

  @Test void unverifiedIdentityIsRejectedBeforeLookup() {
    when(service.authorization.access(false)).thenThrow(new ForbiddenException());
    assertThrows(ForbiddenException.class, () -> service.read(42L));
    verifyNoInteractions(service.jobs, service.configurations);
  }
}