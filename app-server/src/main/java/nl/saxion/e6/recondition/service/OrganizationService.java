package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.OrganizationDao;

@ApplicationScoped
@Transactional(rollbackOn = BusinessException.class)
public class OrganizationService {
  @Inject private OrganizationDao organizationDao;

  public Optional<Organization> getOrganizationByManagedId(String managedId) {
    return organizationDao.findByManagedId(managedId);
  }

  public Organization createOrganization(Organization organization) throws BadRequestException {
    validateManagedId(organization);
    if (!organization.isNew()) {
      throw new BadRequestException("Cannot create an existing organization");
    }
    return organizationDao.save(organization);
  }

  public Organization updateOrganization(Organization organization)
      throws BadRequestException, NotFoundException {
    validateManagedId(organization);
    if (organization.isNew() || organizationDao.find(organization.getId()).isEmpty()) {
      throw new NotFoundException("No such organization: " + organization.getId());
    }
    return organizationDao.merge(organization);
  }

  private void validateManagedId(Organization organization) throws BadRequestException {
    if (organization == null
        || organization.getManagedId() == null
        || organization.getManagedId().isBlank()) {
      throw new BadRequestException("Organization must have a valid managedId");
    }
  }
}