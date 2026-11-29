package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Optional;

import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.Logging;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.slf4j.Logger;

/**
 * Service bean for the management of users.
 *
 * <p>TODO: Security
 *
 * @author Jaap Reitsma
 */
@ApplicationScoped
@Transactional(rollbackOn = BusinessException.class)
@Logging
public class UserService {
  public static final Integer MAX_RESULTS = 10;

  @SuppressWarnings("unused")
  @Inject
  private Logger log;

  @Inject private Validator validator;

  @Inject private SecurityIdentity securityIdentity;

  @Inject private UserDao userDao;
  @Inject private OrganizationDao organizationDao;

  public Optional<Organization> getOrganizationByManagedId(String managedId) {
    return organizationDao.findByManagedId(managedId);
  }

  public Organization createOrganization(Organization organization) throws BadRequestException {
    if (organization == null || organization.getManagedId() == null || organization.getManagedId().isBlank()) {
      throw new BadRequestException("Organization must have a valid managedId");
    }
    return organizationDao.save(organization);
  }


  public Optional<User> getUserByIssuerSubject(String graphName, String issuer, String subject) {
    return userDao.findByIssuerSubject(graphName, issuer, subject);
  }

  /**
   * Lists the Users according the filter criteria.
   *
   * @param graphName the entity graph to use for retrieval.
   * @param filter the the filter to apply
   * @param cursor the cursor
   * @return A paged list of incentives
   */
  public PagedResult<User> listUsers(String graphName, UserFilter filter, Cursor cursor) {
    cursor.validate(MAX_RESULTS, 0);
    var constraintViolations = validator.validate(filter);
    if (!constraintViolations.isEmpty()) {
      throw new ConstraintViolationException(constraintViolations);
    }
    PagedResult<Long> ids = userDao.listCountedUsers(filter, cursor);
    List<User> results = null;
    if (ids.getTotalCount() > 0) {
      // Get the actual data
      results = userDao.loadGraphs(ids.getData(), graphName, User::getId);
    }
    return new PagedResult<>(results, cursor, ids.getTotalCount());
  }

  /**
   * Creates a User.
   *
   * @param user the user record.
   * @return the user record with primary key.
   * @throws BadRequestException When no caller is defined (i.e. anonymous)
   */
  public User createUser(User user) throws BadRequestException {
    if (user.isAnonymous()) {
      throw new BadRequestException("Cannot create an anonymous user");
    }
    if (user.getOrganization() == null) {
      throw new BadRequestException("Cannot create a user without an organization");
    }
    var orgOpt = organizationDao.findByManagedId(user.getOrganization().getManagedId());
    if (orgOpt.isEmpty()) {
      user.setOrganization(createOrganization(user.getOrganization()));
    } else {
      user.setOrganization(orgOpt.get());
    }
    userDao.save(user);
    return user;
  }

  /**
   * Updates an user and the associated fields.
   *
   * @param user the user and data fields to update.
   * @throws NotFoundException If the user does not exist
   */
  public User updateUser(User user) throws NotFoundException {
    try {
      userDao.merge(user);
      return user;
    } catch (IllegalArgumentException ex) {
      throw new NotFoundException("No such user: " + user.getId());
    }
  }

  /**
   * Retrieves the user by id.
   *
   * @param id The local user id
   * @return The user object.
   * @throws NotFoundException if the user is not in the database.
   */
  public User getUser(Long id, String graphName) throws NotFoundException {
    return userDao
        .loadGraph(id, graphName)
        .orElseThrow(() -> new NotFoundException("No such User: " + id));
  }
}
