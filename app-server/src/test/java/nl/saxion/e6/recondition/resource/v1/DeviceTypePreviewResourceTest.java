package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.ForbiddenException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.service.WorkflowSnapshotResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class DeviceTypePreviewResourceTest {
  @Mock private DeviceService deviceService;
  @Mock private SecurityIdentity securityIdentity;
  @Mock private WorkflowSnapshotResolver resolver;
  @Mock private Logger logger;
  @Spy private ObjectMapper objectMapper = new ObjectMapper();
  @InjectMocks private DeviceTypesResource resource;

  private User user() {
    var organization = new Organization();
    organization.setId(7L);
    var user = new User();
    user.setOrganization(organization);
    user.setStatus(UserStatusType.ACTIVE);
    user.setRoles(Set.of("SUPERVISOR"));
    return user;
  }

  @Test
  void returnsStoredSnapshotAndProvenanceForIdentityOrganization() throws Exception {
    var user = user();
    var device = new DeviceType();
    var stored = new ConfigurationPayload();
    stored.setId(42L);
    stored.setSchemaVersion("workflow-snapshot/3");
    stored.setChecksum("checksum");
    stored.setPayload("{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":3,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":4,\"displayName\":\"original\",\"scopeType\":\"ORGANIZATION\"}}],\"sections\":[],\"statusInstructions\":{},\"intakePhotoRequired\":false,\"finalPhotoRequired\":false}");
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(deviceService.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(resolver.previewAndPersist(device, user.getOrganization())).thenReturn(stored);

    var response = resource.createPreviewSnapshot(1L);
    assertEquals(200, response.getStatus());
    var body = (DeviceTypesResource.PreviewSnapshotResponse) response.getEntity();
    assertTrue(body.preview());
    assertEquals(42L, body.snapshotId());
    assertEquals("checksum", body.checksum());
    assertEquals(3L, body.snapshot().sourceConfigurations().getFirst().id());
    assertEquals("original", body.snapshot().sourceConfigurations().getFirst().configurationSet().displayName());
    verify(resolver).previewAndPersist(device, user.getOrganization());
  }

  @Test
  void rejectsInvalidIdentityBeforeLookup() {
    when(securityIdentity.getRealUser()).thenReturn(user());
    var user = securityIdentity.getRealUser();
    user.setRoles(Set.of("OPERATOR"));
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    user.setRoles(Set.of("SUPERVISOR"));
    user.setStatus(UserStatusType.DISABLED);
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(null);
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    verifyNoInteractions(deviceService, resolver);
  }

  @Test
  void rejectsAnonymousAndWorkerIdentities() {
    when(securityIdentity.isAnonymous()).thenReturn(true, false);
    when(securityIdentity.isWorker()).thenReturn(true);
    assertEquals(401, resource.createPreviewSnapshot(1L).getStatus());
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    verifyNoInteractions(deviceService, resolver);
  }

  @Test
  void checksMissingUserOrganizationIdAndRolesBeforeLookup() {
    var user = user();
    when(securityIdentity.getRealUser()).thenReturn(null, user, user, user);
    assertEquals(401, resource.createPreviewSnapshot(1L).getStatus());
    user.getOrganization().setId(null);
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    user.getOrganization().setId(7L);
    user.setRoles(Set.of());
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    user.setRoles(Set.of("TECHNICIAN"));
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    verifyNoInteractions(deviceService, resolver);
  }

  @Test
  void acceptsAdministratorRoleCaseInsensitively() throws Exception {
    var user = user();
    user.setRoles(Set.of("administrator"));
    var device = new DeviceType();
    var stored = new ConfigurationPayload();
    stored.setId(42L);
    stored.setSchemaVersion("workflow-snapshot/3");
    stored.setChecksum("checksum");
    stored.setPayload("{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":3,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":4,\"displayName\":\"original\",\"scopeType\":\"ORGANIZATION\"}}],\"sections\":[],\"statusInstructions\":{},\"intakePhotoRequired\":false,\"finalPhotoRequired\":false}");
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(deviceService.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(resolver.previewAndPersist(device, user.getOrganization())).thenReturn(stored);
    assertEquals(200, resource.createPreviewSnapshot(1L).getStatus());
    verify(resolver).previewAndPersist(device, user.getOrganization());
  }

  @Test
  void mapsMissingForbiddenAndInvalidConfiguration() throws Exception {
    var user = user();
    var device = new DeviceType();
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(deviceService.findDeviceType(1L)).thenReturn(Optional.empty(), Optional.of(device));
    assertEquals(404, resource.createPreviewSnapshot(1L).getStatus());
    when(resolver.previewAndPersist(device, user.getOrganization()))
        .thenThrow(new ForbiddenException(), new NotFoundException("missing"),
            new IllegalArgumentException("invalid"));
    assertEquals(403, resource.createPreviewSnapshot(1L).getStatus());
    assertEquals(404, resource.createPreviewSnapshot(1L).getStatus());
    assertEquals(422, resource.createPreviewSnapshot(1L).getStatus());
  }

  @Test
  void declaresOnlyPreviewRoles() throws Exception {
    var roles = List.of(DeviceTypesResource.class.getMethod("createPreviewSnapshot", Long.class)
        .getAnnotation(RolesAllowed.class).value());
    assertEquals(Set.of("supervisor", "administrator"), Set.copyOf(roles));
  }
}