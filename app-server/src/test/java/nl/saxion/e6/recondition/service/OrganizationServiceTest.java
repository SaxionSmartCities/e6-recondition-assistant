package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OrganizationServiceTest {
  private OrganizationService service;
  private OrganizationDao dao;

  @BeforeEach
  void setUp() throws Exception {
    service = new OrganizationService();
    dao = mock(OrganizationDao.class);
    Field field = OrganizationService.class.getDeclaredField("organizationDao");
    field.setAccessible(true);
    field.set(service, dao);
  }

  @Test
  void listsOrganizations() {
    List<Organization> organizations = List.of(organization(1L, "external-id"));
    when(dao.listAll()).thenReturn(organizations);
    assertSame(organizations, service.listOrganizations());
    verify(dao).listAll();
  }

  @Test
  void findsOrganizationById() {
    Organization organization = organization(1L, "external-id");
    when(dao.find(1L)).thenReturn(Optional.of(organization));
    assertEquals(Optional.of(organization), service.findOrganization(1L));
    verify(dao).find(1L);
  }

  @Test
  void createsOrganization() throws Exception {
    Organization organization = organization(null, "external-id");
    when(dao.save(organization)).thenReturn(organization);
    assertSame(organization, service.createOrganization(organization));
  }

  @Test
  void updatesExistingOrganizationAndReturnsManagedInstance() throws Exception {
    Organization input = organization(1L, "external-id");
    Organization managed = organization(1L, "external-id");
    when(dao.find(1L)).thenReturn(Optional.of(managed));
    when(dao.merge(input)).thenReturn(managed);
    assertSame(managed, service.updateOrganization(input));
  }

  @Test
  void rejectsInvalidOrganizations() {
    assertThrows(BadRequestException.class, () -> service.createOrganization(null));
    assertThrows(BadRequestException.class, () -> service.createOrganization(organization(null, " ")));
    assertThrows(BadRequestException.class, () -> service.createOrganization(organization(1L, "id")));
    assertThrows(BadRequestException.class, () -> service.updateOrganization(organization(1L, null)));
  }

  @Test
  void rejectsMissingOrganizationsOnUpdate() {
    Organization missing = organization(2L, "id");
    when(dao.find(2L)).thenReturn(Optional.empty());
    assertThrows(NotFoundException.class, () -> service.updateOrganization(missing));
    assertThrows(NotFoundException.class, () -> service.updateOrganization(organization(null, "id")));
    verify(dao, never()).merge(missing);
  }

  private Organization organization(Long id, String managedId) {
    Organization organization = new Organization();
    organization.setId(id);
    organization.setManagedId(managedId);
    return organization;
  }
}