package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.JobDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigurationPayloadReadServiceTest {
  private final ConfigurationPayloadReadService service = new ConfigurationPayloadReadService();
  private final User user = new User();

  @BeforeEach void setup() {
    service.authorization = mock(JobAuthorization.class);
    service.jobs = mock(JobDao.class);
    service.configurationPayloadDao = mock(ConfigurationPayloadDao.class);
    var org = new Organization(); org.setId(10L); user.setOrganization(org);
    when(service.authorization.access(false)).thenReturn(user);
  }

  @Test void memberReadsAssociatedPayloadWithoutOwnershipCheck() throws Exception {
    var payload = new ConfigurationPayload();
    when(service.jobs.hasPayloadInOrganization(42, 10)).thenReturn(true);
    when(service.configurationPayloadDao.find(42L)).thenReturn(Optional.of(payload));
    assertSame(payload, service.read(42L));
  }

  @Test void inaccessibleAndMissingReturnNotFound() throws Exception {
    assertThrows(NotFoundException.class, () -> service.read(42L));
    verifyNoInteractions(service.configurationPayloadDao);
    when(service.jobs.hasPayloadInOrganization(43, 10)).thenReturn(true);
    when(service.configurationPayloadDao.find(43L)).thenReturn(Optional.empty());
    assertThrows(NotFoundException.class, () -> service.read(43L));
  }

  @Test void verifiedAdministratorReadsAcrossOrganizations() throws Exception {
    var payload = new ConfigurationPayload();
    when(service.authorization.hasVerifiedRole(user, "administrator")).thenReturn(true);
    when(service.configurationPayloadDao.find(42L)).thenReturn(Optional.of(payload));
    assertSame(payload, service.read(42L));
    verifyNoInteractions(service.jobs);
  }

  @Test void unverifiedIdentityIsRejectedBeforeLookup() {
    when(service.authorization.access(false)).thenThrow(new ForbiddenException());
    assertThrows(ForbiddenException.class, () -> service.read(42L));
    verifyNoInteractions(service.jobs, service.configurationPayloadDao);
  }
}