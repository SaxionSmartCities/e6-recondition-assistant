package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.OrganizationDao;

@ApplicationScoped
@Transactional(rollbackOn = BusinessException.class)
public class OrganizationService {
  @Inject private OrganizationDao organizationDao;

  public List<Organization> listOrganizations() {
    return organizationDao.listAll();
  }

  public Optional<Organization> findOrganization(Long id) {
    return organizationDao.find(id);
  }

  public Optional<Organization> getOrganizationByManagedId(String managedId) {
    return organizationDao.findByManagedId(managedId);
  }

  public Organization reconcileTokenOrganization(Organization tokenOrganization) {
    if (tokenOrganization == null || tokenOrganization.getManagedId() == null
        || tokenOrganization.getManagedId().isBlank()) {
      throw new IllegalArgumentException("Token organization must have a valid managedId");
    }
    try {
      var existing = getOrganizationByManagedId(tokenOrganization.getManagedId());
      if (existing.isEmpty()) {
        tokenOrganization.setStatus(OrgStatusType.ACTIVE);
        return createOrganization(tokenOrganization);
      }
      Organization organization = existing.get();
      if (!Objects.equals(organization.getCode(), tokenOrganization.getCode())
          || !Objects.equals(organization.getDisplayName(), tokenOrganization.getDisplayName())
          || !Objects.equals(organization.getEmailDomain(), tokenOrganization.getEmailDomain())) {
        organization.setCode(tokenOrganization.getCode());
        organization.setDisplayName(tokenOrganization.getDisplayName());
        organization.setEmailDomain(tokenOrganization.getEmailDomain());
        return updateOrganization(organization);
      }
      return organization;
    } catch (BadRequestException | NotFoundException e) {
      throw new IllegalStateException("Cannot synchronize token organization", e);
    }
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