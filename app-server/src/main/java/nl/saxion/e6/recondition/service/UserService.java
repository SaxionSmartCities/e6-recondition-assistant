package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.slf4j.Logger;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Service bean for the management of users.
 *
 * <p>TODO: Security
 *
 * @author Jaap Reitsma
 */
@ApplicationScoped
@Transactional(rollbackOn = BusinessException.class)
//@Logging
public class UserService {
  public static final Integer MAX_RESULTS = 10;

  @SuppressWarnings("unused")
  @Inject
  private Logger log;

  @Inject private Validator validator;

  @Inject private SecurityIdentity securityIdentity;

  @Inject private UserDao userDao;
  @Inject private OrganizationService organizationService;
  @Inject private Event<nl.saxion.e6.recondition.domain.event.UserFirstLoginEvent> userFirstLoginEvent;

  public Optional<Organization> getOrganizationByManagedId(String managedId) {
    return organizationService.getOrganizationByManagedId(managedId);
  }

  public Organization createOrganization(Organization organization) throws BadRequestException {
    return organizationService.createOrganization(organization);
  }


  public Optional<User> getUserByIssuerSubject(String graphName, String issuer, String subject) {
    return userDao.findByIssuerSubject(graphName, issuer, subject);
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW, rollbackOn = BusinessException.class)
  public User reconcileTokenUser(User tokenUser) {
    Objects.requireNonNull(tokenUser, "Token user is required");
    Long issuedAt = tokenUser.getLatestAcceptedIat();
    if (issuedAt == null) {
      throw new InvalidTokenClaimsException("Missing issued-at claim");
    }
    var existing = userDao.findByIssuerSubjectForUpdate(tokenUser.getIssuer(), tokenUser.getSubject());
    if (existing.isPresent() && existing.get().getLatestAcceptedIat() != null
        && issuedAt < existing.get().getLatestAcceptedIat()) {
      throw new InvalidTokenClaimsException("Stale issued-at claim");
    }
    Organization organization =
        organizationService.reconcileTokenOrganization(tokenUser.getOrganization());
    try {
      User result;
      if (existing.isEmpty()) {
        tokenUser.setOrganization(organization);
        tokenUser.setStatus(UserStatusType.ACTIVE);
        result = createUser(tokenUser);
      } else {
        User user = existing.get();
        boolean changed = user.getOrganization() == null
            || !Objects.equals(user.getOrganization().getId(), organization.getId())
            || !Objects.equals(user.getDisplayName(), tokenUser.getDisplayName())
            || !Objects.equals(user.getEmail(), tokenUser.getEmail())
            || !Objects.equals(user.getRoles(), tokenUser.getRoles());
        user.setOrganization(organization);
        user.setDisplayName(tokenUser.getDisplayName());
        user.setEmail(tokenUser.getEmail());
        user.setRoles(tokenUser.getRoles());
        user.setLatestAcceptedIat(issuedAt);
        result = changed ? updateUser(user) : user;
      }
      userDao.flush();
      if (existing.isEmpty() && userFirstLoginEvent != null) {
        userFirstLoginEvent.fire(new nl.saxion.e6.recondition.domain.event.UserFirstLoginEvent(result));
      }
      return result;
    } catch (BadRequestException | NotFoundException e) {
      throw new IllegalStateException("Cannot synchronize token user", e);
    }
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
    var orgOpt = organizationService.getOrganizationByManagedId(user.getOrganization().getManagedId());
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
