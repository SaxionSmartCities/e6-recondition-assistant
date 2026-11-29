package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import nl.saxion.e6.recondition.api.v1.model.OrganizationSummary;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.mapping.OrganizationMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.OrganizationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mapstruct.factory.Mappers;

@ExtendWith(MockitoExtension.class)
class OrganizationsResourceTest {
  @Mock private SecurityIdentity identity;
  @Mock private OrganizationService service;
  @Spy private OrganizationMapper mapper = Mappers.getMapper(OrganizationMapper.class);
  @InjectMocks private OrganizationsResource resource;

  @Test
  void rejectsAnonymousAndNonAdministrators() {
    when(identity.isAnonymous()).thenReturn(true, false);
    assertEquals(401, resource.listOrganizations().getStatus());
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setRoles(Set.of("SUPERVISOR"));
    when(identity.getRealUser()).thenReturn(user);
    assertEquals(403, resource.listOrganizations().getStatus());
    user.setRoles(Set.of("ADMINISTRATOR"));
    user.setStatus(UserStatusType.DISABLED);
    assertEquals(403, resource.listOrganizations().getStatus());
    verifyNoInteractions(service, mapper);
  }

  @Test
  void listsOnlyIdsAndNamesForActiveAdministrator() {
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setRoles(Set.of("ADMINISTRATOR"));
    Organization org = new Organization();
    org.setId(7L);
    org.setDisplayName("Example");
    when(identity.getRealUser()).thenReturn(user);
    when(service.listOrganizations()).thenReturn(List.of(org));
    var response = resource.listOrganizations();
    assertEquals(200, response.getStatus());
    assertEquals(List.of(new OrganizationSummary().id(7L).displayName("Example")), response.getEntity());
  }
}