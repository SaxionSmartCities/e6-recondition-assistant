package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;
import java.util.Optional;
import nl.saxion.e6.recondition.config.Resources;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.support.JpaInjectHelper;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import nl.saxion.e6.recondition.filter.BaseFilter;
import nl.saxion.e6.recondition.filter.SortDirection;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.hibernate.Hibernate;
import org.jboss.arquillian.container.test.api.Deployment;
import org.jboss.arquillian.junit5.ArquillianExtension;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.asset.EmptyAsset;
import org.jboss.shrinkwrap.api.spec.WebArchive;
import org.jboss.shrinkwrap.resolver.impl.gradle.Gradle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ArquillianExtension.class)
public class UserDaoIT {

  @Deployment
  public static WebArchive createDeployment() {
    var deps =
        Gradle.resolver()
            .forProjectDirectory(".")
            .importCompileAndRuntime()
            .resolve()
            .as(WebArchive.class);
    return ShrinkWrap.create(WebArchive.class, "test-user-dao.war")
        .addAsLibraries(deps)
        .addPackage(User.class.getPackage())
        .addClass(JsonNodeConverter.class)
        .addClasses(AbstractDao.class, UserDao.class)
        .addClasses(BaseFilter.class, SortDirection.class, UserFilter.class)
        .addClasses(Cursor.class, PagedResult.class)
        .addClasses(
            SecurityIdentity.class, JpaInjectHelper.class, MockSecurityIdentityProducer.class)
        .addClasses(UserDaoIT.class)
        .addClass(Resources.class)
        .addAsResource("persistence-test.xml", "META-INF/persistence.xml")
        .addAsResource("log4j.properties")
        .addAsWebInfResource(EmptyAsset.INSTANCE, "beans.xml");
  }

  @Inject private UserDao userDao;

  @PersistenceContext(unitName = "pu-ra")
  private EntityManager em;

  @Inject private UserTransaction utx;
  private User caller;

  @BeforeEach
  void setUp() throws Exception {
    utx.begin();
    em.joinTransaction();
    User user = new User();
    user.setIssuer("https://auth.test.com");
    user.setSubject("test-subject");
    user.setEmail("test@test.com");
    user.setDisplayName("Test User");
    user.setStatus(UserStatusType.ACTIVE);
    em.persist(user);
    em.flush();

    caller = user;
    MockSecurityIdentityProducer.setCaller(user);
    System.out.println("Caller set");
  }

  @AfterEach
  void tearDown() throws Exception {
    if (utx.getStatus() == jakarta.transaction.Status.STATUS_ACTIVE) {
      utx.rollback();
    }
  }

  @Test
  void testFindByIssuerSubject_WithOrganizationGraph() {
    System.out.println("Start testFindByIssuerSubject_WithOrganizationGraph");

    // Arrange
    Organization org = new Organization();
    org.setCode("TESTORG");
    org.setDisplayName("Test Organization");
    org.setEmailDomain("test.com");
    org.setStatus(OrgStatusType.ACTIVE);
    em.persist(org);

    User user = em.find(User.class, caller.getId());
    System.out.println("User found: " + user.getId());
    user.setOrganization(org);

    em.flush();
    em.clear(); // Clear persistence context to ensure we fetch from DB

    // Act
    Optional<User> foundUserOpt =
        userDao.findByIssuerSubject(
            User.USER_ORGANIZATION, "https://auth.test.com", "test-subject");

    // Assert
    assertTrue(foundUserOpt.isPresent());
    User foundUser = foundUserOpt.get();
    assertEquals("test-subject", foundUser.getSubject());

    // Check if organization is fetched
    assertNotNull(foundUser.getOrganization());
    assertTrue(
        Hibernate.isInitialized(foundUser.getOrganization()),
        "Organization should be initialized by the entity graph");
    assertEquals("TESTORG", foundUser.getOrganization().getCode());

    //    userDao
    //            .loadGraph(user.getId(), User.USER_ORGANIZATION)
    //            .orElseThrow(() -> new NotFoundException("No such user: " + user.getId()));
  }
}
