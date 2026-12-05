package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.repository.UserDao;
import org.flywaydb.core.Flyway;
import org.hibernate.resource.beans.container.spi.BeanContainer;
import org.hibernate.resource.beans.container.spi.ContainedBean;
import org.hibernate.resource.beans.spi.BeanInstanceProducer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static nl.saxion.e6.recondition.security.IdentityReconciliationCoordinator.POSTGRES_UNIQUE_CONSTRAINT_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class IdentityReconciliationPostgresTest {
    private PGSimpleDataSource source;
    private nl.saxion.e6.recondition.PostgresTestDatabase database;
    private EntityManagerFactory factory;

    @BeforeEach
    void setUp() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        database = new nl.saxion.e6.recondition.PostgresTestDatabase(url);
        source = database.source();
        Flyway.configure().dataSource(source)
                .locations("classpath:db/migration").target("0").load().migrate();
        factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
                "jakarta.persistence.nonJtaDataSource", source,
                "hibernate.hbm2ddl.auto", "none",
                "hibernate.resource.beans.container", new TestBeanContainer()));
    }

    @AfterEach
    void tearDown() throws Exception {
      if (factory != null) {
        factory.close();
      }
      if (database != null) {
        database.close();
      }
    }

    @Test
    void sameUserAndNewOrganizationRaceExposesUniqueConflict() throws Exception {
        assertNewOrganizationRace("one", "one", 1);
    }

    @Test
    void differentUsersAndNewOrganizationRaceExposesUniqueConflict() throws Exception {
        assertNewOrganizationRace("one", "two", 1);
    }

    @Test
    void sameNewUserInExistingOrganizationRaceExposesUniqueConflict() throws Exception {
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (10, 'org', 'Organization', 'org.test', 'managed', 'ACTIVE', 0)");
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Throwable> results = concurrently(
                () -> reconcile("one", null, barrier), () -> reconcile("one", null, barrier));
        assertEquals(1, results.stream().filter(t -> t == null).count());
        assertEquals(1, results.stream().filter(IdentityReconciliationPostgresTest::uniqueViolation).count());
        assertEquals(1, count("organization"));
        assertEquals(1, count("app_user"));
    }

    private void assertNewOrganizationRace(String first, String second, int expectedUsers)
            throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Throwable> results = concurrently(
                () -> reconcile(first, barrier, null), () -> reconcile(second, barrier, null));
        assertEquals(1, results.stream().filter(t -> t == null).count());
        assertEquals(1, results.stream().filter(IdentityReconciliationPostgresTest::uniqueViolation).count());
        assertEquals(1, count("organization"));
        assertEquals(expectedUsers, count("app_user"));
    }

    @Test
    void existingDisabledIdentityAndInactiveOrganizationRemainUnchangedConcurrently() throws Exception {
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (10, 'org', 'Organization', 'org.test', 'managed', 'INACTIVE', 0)");
        sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, display_name, status) VALUES (10, 10, 'one@org.test', 'issuer', 'one', 'one', 'DISABLED')");
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Throwable> results = concurrently(
                () -> reconcile("one", null, barrier), () -> reconcile("one", null, barrier));
        assertTrue(results.stream().allMatch(t -> t == null), results.toString());
        try (Connection connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT u.status, o.status FROM app_user u JOIN organization o ON o.id = u.organization_id")) {
            assertTrue(rows.next());
            assertEquals("DISABLED", rows.getString(1));
            assertEquals("INACTIVE", rows.getString(2));
        }
        assertEquals(1, count("app_user"));
        assertEquals(1, count("organization"));
    }

    @Test
    void userConstraintFailureRollsBackNewOrganization() throws Exception {
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (10, 'existing', 'Existing', 'org.test', 'existing', 'ACTIVE', 0)");
        sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, display_name, status) VALUES (10, 10, 'one@org.test', 'issuer', 'other', 'other', 'ACTIVE')");

        Throwable failure = capture(() -> reconcile("one", null, null));

        assertTrue(uniqueViolation(failure), String.valueOf(failure));
        assertEquals(1, count("organization"));
        assertEquals(1, count("app_user"));
        try (Connection connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM organization WHERE managed_id = 'managed'")) {
            assertTrue(rows.next());
            assertEquals(0, rows.getLong(1));
        }
    }

    @Test
    void newerLockedTransactionPreventsOlderTokenFromOverwritingIt() throws Exception {
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (10, 'org', 'Organization', 'org.test', 'managed', 'ACTIVE', 0)");
        sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, display_name, status, latest_accepted_iat) VALUES (10, 10, 'one@org.test', 'issuer', 'one', 'one', 'ACTIVE', 10)");
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch olderStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var newer = executor.submit(() -> capture(() -> reconcile("one", null, null, 200L, "new@org.test", locked, release, null)));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            var older = executor.submit(() -> capture(() -> reconcile("one", null, null, 100L, "old@org.test", null, null, olderStarted)));
            try {
                assertTrue(olderStarted.await(10, TimeUnit.SECONDS));
            } finally {
                release.countDown();
            }
            assertEquals(null, newer.get(30, TimeUnit.SECONDS));
            assertInstanceOf(nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException.class, older.get(30, TimeUnit.SECONDS));
        } finally {
            release.countDown();
        }
        try (Connection connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT email, latest_accepted_iat FROM app_user WHERE subject = 'one'")) {
            assertTrue(rows.next());
            assertEquals("new@org.test", rows.getString(1));
            assertEquals(200L, rows.getLong(2));
        }
    }

    @Test
    void failedNewerUpdateRollsBackTimestamp() throws Exception {
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (10, 'org', 'Organization', 'org.test', 'managed', 'ACTIVE', 0)");
        sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, display_name, status, latest_accepted_iat) VALUES (10, 10, 'one@org.test', 'issuer', 'one', 'one', 'ACTIVE', 10), (11, 10, 'taken@org.test', 'issuer', 'other', 'other', 'ACTIVE', 10)");
        Throwable failure = capture(() -> reconcile("one", null, null, 200L, "taken@org.test", null, null, null));
        assertTrue(uniqueViolation(failure), String.valueOf(failure));
        try (Connection connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT email, latest_accepted_iat FROM app_user WHERE subject = 'one'")) {
            assertTrue(rows.next());
            assertEquals("one@org.test", rows.getString(1));
            assertEquals(10L, rows.getLong(2));
        }
    }

    private void reconcile(String subject, CyclicBarrier organizationBarrier, CyclicBarrier userBarrier)
            throws Exception {
        reconcile(subject, organizationBarrier, userBarrier, 100L, subject + "@org.test", null, null, null);
    }

    private void reconcile(String subject, CyclicBarrier organizationBarrier, CyclicBarrier userBarrier,
            long issuedAt, String email, CountDownLatch locked, CountDownLatch release, CountDownLatch started)
            throws Exception {
        EntityManager em = factory.createEntityManager();
        try {
            em.getTransaction().begin();
            OrganizationDao organizations = new OrganizationDao() {
                @Override
                public Optional<Organization> findByManagedId(String managedId) {
                    Optional<Organization> result = super.findByManagedId(managedId);
                  if (organizationBarrier != null && result.isEmpty()) {
                    await(organizationBarrier);
                  }
                    return result;
                }
            };
            inject(organizations, OrganizationDao.class, "em", em);
            UserDao users = new UserDao() {
                @Override
                public Optional<User> findByIssuerSubjectForUpdate(String issuer, String subject) {
                    if (started != null) started.countDown();
                    Optional<User> result = super.findByIssuerSubjectForUpdate(issuer, subject);
                    if (locked != null) {
                        locked.countDown();
                        try {
                            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting to release lock");
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(e);
                        }
                    }
                  if (userBarrier != null && result.isEmpty()) {
                    await(userBarrier);
                  }
                    return result;
                }
            };
            inject(users, UserDao.class, "em", em);
            OrganizationService organizationService = new OrganizationService();
            inject(organizationService, OrganizationService.class, "organizationDao", organizations);
            UserService service = new UserService();
            inject(service, UserService.class, "organizationService", organizationService);
            inject(service, UserService.class, "userDao", users);
            Organization org = new Organization();
            org.setManagedId("managed");
            org.setCode("org");
            org.setDisplayName("Organization");
            org.setEmailDomain("org.test");
            org.setStatus(OrgStatusType.ACTIVE);
            User user = new User();
            user.setIssuer("issuer");
            user.setSubject(subject);
            user.setEmail(email);
            user.setDisplayName(subject);
            user.setOrganization(org);
            user.setStatus(UserStatusType.ACTIVE);
            user.setLatestAcceptedIat(issuedAt);
            service.reconcileTokenUser(user);
            em.getTransaction().commit();
        } finally {
          if (em.getTransaction().isActive()) {
            em.getTransaction().rollback();
          }
            em.close();
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    private static List<Throwable> concurrently(Action first, Action second) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> capture(first));
            var b = executor.submit(() -> capture(second));
            return java.util.Arrays.asList(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        }
    }

    private static Throwable capture(Action action) {
        try {
            action.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean uniqueViolation(Throwable t) {
        while (t != null) {
          if (t instanceof SQLException sql && POSTGRES_UNIQUE_CONSTRAINT_VIOLATION.equals(sql.getSQLState())) {
            return true;
          }
            t = t.getCause();
        }
        return false;
    }

    private long count(String table) throws SQLException {
        try (Connection connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private void sql(String query) throws SQLException {
        try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
            statement.execute(query);
        }
    }

    private static void inject(Object target, Class<?> type, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static class TestBeanContainer implements BeanContainer {
        @Override
        public <B> ContainedBean<B> getBean(Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
            B bean = producer.produceBeanInstance(type);
            if (bean instanceof JsonNodeConverter) {
                try {
                    inject(bean, JsonNodeConverter.class, "objectMapper", new ObjectMapper());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            return new ContainedBean<>() {
                public Class<B> getBeanClass() {
                    return type;
                }

                public B getBeanInstance() {
                    return bean;
                }
            };
        }

        @Override
        public <B> ContainedBean<B> getBean(String name, Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
            return getBean(type, options, producer);
        }

        @Override
        public void stop() {
        }
    }
}
