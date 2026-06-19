package nl.saxion.e6.recondition.service;

import jakarta.annotation.Resource;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.Logging;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.slf4j.Logger;

/**
 * Stateless bean for the management of the ledger.
 *
 * <p>TODO: Security
 *
 * @author Jaap Reitsma
 */
@Stateless
@Logging
public class UserService {
  public static final Integer MAX_RESULTS = 10;

  @SuppressWarnings("unused")
  @Inject
  private Logger log;

  @Inject private Validator validator;

  @Resource protected SessionContext sessionContext;

  @Inject private UserDao userDao;

  //    private boolean isAllowed(String targetedManagedIdentity) {
  //    	return sessionContext.isCallerInRole("admin") || Objects.equals(targetedManagedIdentity,
  // sessionContext.getCallerPrincipal().getName());
  //    }

  public Optional<User> getUserByIssuerSubject(String issuer, String subject) {
    return userDao.findByIssuerSubject(issuer, subject);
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
    PagedResult<Long> ids = userDao.listCountedUsers(filter, Cursor.COUNTING_CURSOR);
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
    //    	if (!isAllowed(user.getManagedIdentity())) {
    //    		throw new SecurityException("You are not allowed to create some other user");
    //    	}
    userDao.save(user);
    return user;
  }

  /**
   * Updates an user and the associated fields.
   *
   * @param user the user and data fields to update.
   * @throws NotFoundException If the user does not exist
   */
  public void updateUser(User user) throws NotFoundException {
    //    	if (!isAllowed(user.getManagedIdentity())) {
    //    		throw new SecurityException("You are not allowed to change the attributes of user " +
    // user.getManagedIdentity());
    //    	}
    try {
      userDao.merge(user);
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
  public User getUser(Long id) throws NotFoundException {
    var dbUser = userDao.find(id).orElseThrow(() -> new NotFoundException("No such User: " + id));
    //    	if (!isAllowed(dbUser.getManagedIdentity())) {
    //    		throw new SecurityException("You are not allowed to retrieve the attributes of user " +
    // id);
    //    	}

    return dbUser;
  }
}
