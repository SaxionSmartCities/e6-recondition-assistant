package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.mapping.OrganizationMapper;
import nl.saxion.e6.recondition.service.OrganizationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationsResourceTest {
  @Mock private OrganizationService service;
  @Spy private OrganizationMapper mapper = Mappers.getMapper(OrganizationMapper.class);
  @InjectMocks private OrganizationsResource resource;

  @Test
  void declaresAdministratorRole() throws NoSuchMethodException {
    RolesAllowed roles =
        OrganizationsResource.class.getMethod("listOrganizations").getAnnotation(RolesAllowed.class);
    assertArrayEquals(new String[] {"administrator"}, roles.value());
  }

  @Test
  void listsOnlyIdsAndNames() {
    Organization org = new Organization();
    org.setId(7L);
    org.setDisplayName("Example");
    when(service.listOrganizations()).thenReturn(List.of(org));
    var response = resource.listOrganizations();
    assertEquals(200, response.getStatus());
    assertEquals(List.of(new nl.saxion.e6.recondition.api.v1.model.Organization().id(7L).displayName("Example")), response.getEntity());
  }
}