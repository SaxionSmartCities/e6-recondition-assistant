package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.EntityManagerFactory;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import org.hibernate.graph.GraphSemantic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserDaoTest {

  @Mock private EntityManager em;
  @Mock private TypedQuery<User> typedQuery;
  @Mock private EntityGraph<User> entityGraph;
  @Mock private EntityManagerFactory emf;
  @Mock private PersistenceUnitUtil persistenceUnitUtil;

  @InjectMocks private UserDao userDao;

  private User testUser;
  private Organization testOrg;

  @BeforeEach
  void setUp() {
    testOrg = new Organization();
    testOrg.setId(10L);
    testOrg.setCode("TESTORG");
    testOrg.setDisplayName("Test Organization");

    testUser = new User();
    testUser.setId(1L);
    testUser.setIssuer("https://auth.test.com");
    testUser.setSubject("test-subject");
    testUser.setEmail("test@test.com");
    testUser.setDisplayName("Test User");
    testUser.setOrganization(testOrg);
  }

  @Test
  void testFindByIssuerSubject_Success() {
    String queryStr = "select u from User u where u.issuer = :issuer and u.subject = :subject";
    when(em.createQuery(queryStr, User.class)).thenReturn(typedQuery);
    when(em.getEntityGraph(User.USER_ORGANIZATION)).thenReturn((EntityGraph) entityGraph);
    when(typedQuery.getResultList()).thenReturn(List.of(testUser));

    Optional<User> result =
        userDao.findByIssuerSubject(
            User.USER_ORGANIZATION, "https://auth.test.com", "test-subject");

    assertTrue(result.isPresent());
    assertEquals("test-subject", result.get().getSubject());
    assertEquals("TESTORG", result.get().getOrganization().getCode());
    verify(typedQuery).setParameter("issuer", "https://auth.test.com");
    verify(typedQuery).setParameter("subject", "test-subject");
    verify(typedQuery).setHint(eq(GraphSemantic.LOAD.getJakartaHintName()), eq(entityGraph));
  }

  @Test
  void testFindByIssuerSubject_Empty() {
    String queryStr = "select u from User u where u.issuer = :issuer and u.subject = :subject";
    when(em.createQuery(queryStr, User.class)).thenReturn(typedQuery);
    when(em.getEntityGraph(User.USER_ORGANIZATION)).thenReturn((EntityGraph) entityGraph);
    when(typedQuery.getResultList()).thenReturn(Collections.emptyList());

    Optional<User> result =
        userDao.findByIssuerSubject(
            User.USER_ORGANIZATION, "https://auth.test.com", "non-existent");

    assertFalse(result.isPresent());
  }

  @Test
  void testFindByIssuerSubject_MultipleUsers_ThrowsException() {
    String queryStr = "select u from User u where u.issuer = :issuer and u.subject = :subject";
    User secondUser = new User();
    secondUser.setId(2L);
    when(em.createQuery(queryStr, User.class)).thenReturn(typedQuery);
    when(em.getEntityGraph(User.USER_ORGANIZATION)).thenReturn((EntityGraph) entityGraph);
    when(typedQuery.getResultList()).thenReturn(List.of(testUser, secondUser));

    assertThrows(
        IllegalStateException.class,
        () ->
            userDao.findByIssuerSubject(
                User.USER_ORGANIZATION, "https://auth.test.com", "test-subject"));
  }

  @Test
  void testLoadGraph() {
    when(em.getEntityGraph(User.USER_ORGANIZATION)).thenReturn((EntityGraph) entityGraph);
    when(em.find(eq(User.class), eq(1L), anyMap())).thenReturn(testUser);

    Optional<User> result = userDao.loadGraph(1L, User.USER_ORGANIZATION);

    assertTrue(result.isPresent());
    assertEquals(1L, result.get().getId());
    verify(em).find(eq(User.class), eq(1L), eq(Map.of(GraphSemantic.LOAD.getJakartaHintName(), entityGraph)));
  }

  @Test
  void testFetchGraph() {
    when(em.getEntityGraph(User.USER_ORGANIZATION_SUBGRAPH)).thenReturn((EntityGraph) entityGraph);
    when(em.find(eq(User.class), eq(1L), anyMap())).thenReturn(testUser);

    Optional<User> result = userDao.fetchGraph(1L, User.USER_ORGANIZATION_SUBGRAPH);

    assertTrue(result.isPresent());
    assertEquals(1L, result.get().getId());
    verify(em).find(eq(User.class), eq(1L), eq(Map.of(GraphSemantic.FETCH.getJakartaHintName(), entityGraph)));
  }

  @Test
  void testCrudOperations() {
    when(em.find(User.class, 1L)).thenReturn(testUser);
    when(em.merge(testUser)).thenReturn(testUser);

    Optional<User> found = userDao.find(1L);
    assertTrue(found.isPresent());
    assertEquals(1L, found.get().getId());

    User saved = userDao.save(testUser);
    assertEquals(testUser, saved);
    verify(em).persist(testUser);

    User merged = userDao.merge(testUser);
    assertEquals(testUser, merged);
    verify(em).merge(testUser);

    userDao.remove(testUser);
    verify(em).remove(testUser);

    userDao.flush();
    verify(em).flush();

    userDao.clear();
    verify(em).clear();
  }

  @Test
  void testIsLoaded() {
    when(em.getEntityManagerFactory()).thenReturn(emf);
    when(emf.getPersistenceUnitUtil()).thenReturn(persistenceUnitUtil);
    when(persistenceUnitUtil.isLoaded(testUser)).thenReturn(true);
    when(persistenceUnitUtil.isLoaded(testUser, "organization")).thenReturn(true);

    assertTrue(userDao.isLoaded(testUser));
    assertTrue(userDao.isLoaded(testUser, "organization"));
  }
}
