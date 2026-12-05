package nl.saxion.e6.recondition.testharness;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.persistence.EntityManager;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Status;
import jakarta.transaction.UserTransaction;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import nl.saxion.e6.recondition.security.IdentityReconciliationCoordinator;
import org.eclipse.microprofile.jwt.JsonWebToken;

/** Only deploy to an isolated server with a disposable database. */
@WebServlet("/identity-transaction-test")
public class IdentityTransactionHarnessServlet extends HttpServlet {
  @Inject IdentityReconciliationCoordinator coordinator;
  @Inject EntityManager em;
  @Resource UserTransaction transaction;
  @Resource(lookup = "java:jboss/datasources/RA") DataSource dataSource;
  @Resource(lookup = "java:comp/DefaultManagedExecutorService") ManagedExecutorService executor;

  @Override protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
    var output = new java.io.StringWriter();
    var writer = new java.io.PrintWriter(output);
    try {
      JsonWebToken token = token("identity-subject", "user@identity.test", "identityorg", "identity-managed", "identity.test");
      transaction.begin();
      em.createNativeQuery("INSERT INTO organization (id, code, display_name, email_domain, managed_id, status, record_version) VALUES (-1, 'outermarker', 'Outer', 'outer.test', 'outer-marker', 'ACTIVE', 0)").executeUpdate();
      var user = coordinator.reconcile(token);
      if (user.getId() == null || transaction.getStatus() != Status.STATUS_ACTIVE) {
        throw new AssertionError("Reconciliation did not return or restore the active outer transaction");
      }
      transaction.rollback();
      transaction.begin();
      Number marker = (Number) em.createNativeQuery("SELECT count(*) FROM organization WHERE managed_id = 'outer-marker'").getSingleResult();
      Number reconciled = (Number) em.createNativeQuery("SELECT count(*) FROM app_user u JOIN organization o ON o.id = u.organization_id WHERE u.issuer = 'identity-issuer' AND u.subject = 'identity-subject' AND o.managed_id = 'identity-managed'").getSingleResult();
      transaction.commit();
      if (marker.longValue() != 0 || reconciled.longValue() != 1) {
        throw new AssertionError("Expected rolled-back marker and committed identity: " + marker + ", " + reconciled);
      }
      writer.println("PASS outer rollback preserved reconciled identity");
      boolean passed = true;
      passed &= runCase(writer, "unrelated user uniqueness propagated and new organization rolled back", this::failureRollback);
      passed &= runCase(writer, "same-user shared-organization race converged after competing inserts", this::race);
      passed &= runCase(writer, "same new user in existing organization converged after competing inserts", this::existingOrganizationRace);
      passed &= runCase(writer, "different users creating shared organization converged after competing inserts", this::differentUsersRace);
      passed &= runCase(writer, "persistent optimistic conflict stopped after three attempts", this::retryLimit);
      passed &= runCase(writer, "stale token leaves committed identity unchanged", this::staleToken);
      if (!passed) response.setStatus(500);
    } catch (Throwable failure) {
      try {
        if (transaction.getStatus() != Status.STATUS_NO_TRANSACTION) transaction.rollback();
      } catch (Exception cleanup) {
        failure.addSuppressed(cleanup);
      }
      response.setStatus(500);
      failure.printStackTrace(writer);
    }
    response.getWriter().print(output.toString());
  }

  @FunctionalInterface
  private interface Case { void run() throws Exception; }

  private boolean runCase(java.io.PrintWriter writer, String name, Case test) {
    try {
      test.run();
      writer.println("PASS " + name);
      return true;
    } catch (Throwable failure) {
      writer.println("FAIL " + name);
      failure.printStackTrace(writer);
      return false;
    }
  }

  private JsonWebToken token(String subject, String email, String code, String managedId, String domain) {
    return token(subject, email, code, managedId, domain, 100L);
  }

  private JsonWebToken token(String subject, String email, String code, String managedId, String domain, long issuedAt) {
    var organization = Json.createObjectBuilder().add(code, Json.createObjectBuilder()
        .add("id", managedId).add("domain", domain)
        .add("displayName", Json.createArrayBuilder().add("Identity Org"))).build();
    return (JsonWebToken) Proxy.newProxyInstance(getClass().getClassLoader(),
        new Class<?>[] {JsonWebToken.class}, (proxy, method, args) -> switch (method.getName()) {
          case "getSubject" -> subject;
          case "getIssuer" -> "identity-issuer";
          case "getGroups" -> Set.of();
          case "getClaim" -> switch ((String) args[0]) {
            case "email" -> email;
            case "iat" -> issuedAt;
            case "organization" -> organization;
            default -> null;
          };
          default -> null;
        });
  }

  private void staleToken() throws Exception {
    coordinator.reconcile(token("ordering-subject", "new@ordering.test", "orderingorg", "ordering-managed", "ordering.test", 200L));
    try {
      coordinator.reconcile(token("ordering-subject", "old@ordering.test", "orderingorg", "ordering-managed", "ordering.test", 100L));
      throw new AssertionError("Expected stale token rejection");
    } catch (nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException expected) {
      // Expected before any identity changes are made.
    }
    try (Connection c = dataSource.getConnection(); var s = c.createStatement();
         var r = s.executeQuery("SELECT email, latest_accepted_iat FROM app_user WHERE subject = 'ordering-subject'")) {
      if (!r.next() || !"new@ordering.test".equals(r.getString(1)) || r.getLong(2) != 200L) {
        throw new AssertionError("Stale token changed the committed identity");
      }
    }
  }

  private void failureRollback() throws Exception {
    try (Connection c = dataSource.getConnection(); var s = c.createStatement()) {
      s.execute("CREATE SEQUENCE harness_org_inserts");
      s.execute("CREATE FUNCTION harness_count_org() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.managed_id = 'failure-managed' THEN PERFORM nextval('harness_org_inserts'); END IF; RETURN NEW; END $$");
      s.execute("CREATE TRIGGER harness_count_org BEFORE INSERT ON organization FOR EACH ROW EXECUTE FUNCTION harness_count_org()");
    }
    try {
      try {
        coordinator.reconcile(token("different-subject", "user@identity.test", "failureorg", "failure-managed", "failure.test"));
        throw new AssertionError("Expected duplicate email failure");
      } catch (Exception failure) {
        boolean unique = false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
          if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())
              && sql.getMessage().contains("unique_issuer_email")) unique = true;
        }
        if (!unique) throw new AssertionError("Expected unique_issuer_email failure", failure);
      }
      try (Connection c = dataSource.getConnection(); var s = c.createStatement()) {
        try (var r = s.executeQuery("SELECT last_value, is_called FROM harness_org_inserts")) {
          r.next();
          if (!r.getBoolean(2) || r.getLong(1) != 1) throw new AssertionError("Expected exactly one attempted organization insert");
        }
        try (var r = s.executeQuery("SELECT count(*) FROM organization WHERE managed_id = 'failure-managed'")) {
          r.next();
          if (r.getLong(1) != 0) throw new AssertionError("Failed reconciliation committed organization");
        }
      }
    } finally {
      try (Connection c = dataSource.getConnection(); var s = c.createStatement()) {
        s.execute("DROP TRIGGER harness_count_org ON organization");
        s.execute("DROP FUNCTION harness_count_org()");
        s.execute("DROP SEQUENCE harness_org_inserts");
      }
    }
  }

  private void race() throws Exception {
    try (Connection control = dataSource.getConnection(); var s = control.createStatement()) {
      s.execute("CREATE SEQUENCE harness_race_inserts");
      s.execute("CREATE FUNCTION harness_race_org() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.managed_id = 'race-managed' THEN PERFORM nextval('harness_race_inserts'); PERFORM pg_advisory_xact_lock(718231); END IF; RETURN NEW; END $$");
      s.execute("CREATE TRIGGER harness_race_org BEFORE INSERT ON organization FOR EACH ROW EXECUTE FUNCTION harness_race_org()");
      s.execute("SELECT pg_advisory_lock(718231)");
      try {
        var a = executor.submit(() -> coordinator.reconcile(token("race-subject", "race@race.test", "raceorg", "race-managed", "race.test")).getId());
        var b = executor.submit(() -> coordinator.reconcile(token("race-subject", "race@race.test", "raceorg", "race-managed", "race.test")).getId());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        boolean both = false;
        while (System.nanoTime() < deadline) {
          try (var r = s.executeQuery("SELECT last_value, is_called FROM harness_race_inserts")) {
            r.next();
            if (r.getBoolean(2) && r.getLong(1) == 2) { both = true; break; }
          }
          Thread.sleep(50);
        }
        if (!both) throw new AssertionError("Both transactions did not reach competing inserts");
        s.execute("SELECT pg_advisory_unlock(718231)");
        if (!a.get(30, TimeUnit.SECONDS).equals(b.get(30, TimeUnit.SECONDS))) throw new AssertionError("Race returned different users");
        try (var r = s.executeQuery("SELECT (SELECT count(*) FROM organization WHERE managed_id = 'race-managed'), (SELECT count(*) FROM app_user WHERE issuer = 'identity-issuer' AND subject = 'race-subject')")) {
          r.next();
          if (r.getLong(1) != 1 || r.getLong(2) != 1) throw new AssertionError("Race persisted duplicate or missing rows");
        }
      } finally {
        s.execute("SELECT pg_advisory_unlock(718231)");
        s.execute("DROP TRIGGER harness_race_org ON organization");
        s.execute("DROP FUNCTION harness_race_org()");
        s.execute("DROP SEQUENCE harness_race_inserts");
      }
    }
  }

  private void existingOrganizationRace() throws Exception {
    coordinator.reconcile(token("existing-seed", "seed@existing.test", "existingorg", "existing-managed", "existing.test"));
    synchronizedRace("app_user", "NEW.subject = 'existing-race'", 718232,
        token("existing-race", "race@existing.test", "existingorg", "existing-managed", "existing.test"),
        token("existing-race", "race@existing.test", "existingorg", "existing-managed", "existing.test"), true,
        "SELECT (SELECT count(*) FROM organization WHERE managed_id = 'existing-managed'), (SELECT count(*) FROM app_user WHERE subject = 'existing-race')", 1);
  }

  private void differentUsersRace() throws Exception {
    synchronizedRace("organization", "NEW.managed_id = 'shared-managed'", 718233,
        token("shared-a", "a@shared.test", "sharedorg", "shared-managed", "shared.test"),
        token("shared-b", "b@shared.test", "sharedorg", "shared-managed", "shared.test"), false,
        "SELECT (SELECT count(*) FROM organization WHERE managed_id = 'shared-managed'), (SELECT count(*) FROM app_user u JOIN organization o ON o.id = u.organization_id WHERE o.managed_id = 'shared-managed' AND u.subject IN ('shared-a', 'shared-b'))", 2);
  }

  private void synchronizedRace(String table, String condition, int lock, JsonWebToken first,
      JsonWebToken second, boolean sameUser, String verify, int users) throws Exception {
    try (Connection control = dataSource.getConnection(); var s = control.createStatement()) {
      s.execute("CREATE SEQUENCE harness_extra_inserts");
      s.execute("CREATE FUNCTION harness_extra_insert() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF "
          + condition + " THEN PERFORM nextval('harness_extra_inserts'); PERFORM pg_advisory_xact_lock(" + lock + "); END IF; RETURN NEW; END $$");
      s.execute("CREATE TRIGGER harness_extra_insert BEFORE INSERT ON " + table + " FOR EACH ROW EXECUTE FUNCTION harness_extra_insert()");
      s.execute("SELECT pg_advisory_lock(" + lock + ")");
      java.util.concurrent.Future<?> a = null;
      java.util.concurrent.Future<?> b = null;
      try {
        a = executor.submit(() -> coordinator.reconcile(first).getId());
        b = executor.submit(() -> coordinator.reconcile(second).getId());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        boolean both = false;
        while (System.nanoTime() < deadline) {
          try (var r = s.executeQuery("SELECT last_value, is_called FROM harness_extra_inserts")) {
            r.next();
            if (r.getBoolean(2) && r.getLong(1) == 2) { both = true; break; }
          }
          Thread.sleep(50);
        }
        if (!both) throw new AssertionError("Both transactions did not reach competing " + table + " inserts");
        s.execute("SELECT pg_advisory_unlock(" + lock + ")");
        Object idA = a.get(30, TimeUnit.SECONDS);
        Object idB = b.get(30, TimeUnit.SECONDS);
        if (idA.equals(idB) != sameUser) throw new AssertionError("Unexpected user identities");
        try (var r = s.executeQuery(verify)) {
          r.next();
          if (r.getLong(1) != 1 || r.getLong(2) != users) throw new AssertionError("Unexpected race rows");
        }
      } finally {
        s.execute("SELECT pg_advisory_unlock(" + lock + ")");
        if (a != null && !a.isDone()) a.cancel(true);
        if (b != null && !b.isDone()) b.cancel(true);
        s.execute("DROP TRIGGER harness_extra_insert ON " + table);
        s.execute("DROP FUNCTION harness_extra_insert()");
        s.execute("DROP SEQUENCE harness_extra_inserts");
      }
    }
  }

  private void retryLimit() throws Exception {
    coordinator.reconcile(token("limit-subject", "before@limit.test", "limitorg", "limit-managed", "limit.test"));
    try (Connection c = dataSource.getConnection(); var s = c.createStatement()) {
      s.execute("CREATE SEQUENCE harness_update_attempts");
      s.execute("CREATE FUNCTION harness_stale_update() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.subject = 'limit-subject' THEN PERFORM nextval('harness_update_attempts'); RETURN NULL; END IF; RETURN NEW; END $$");
      s.execute("CREATE TRIGGER harness_stale_update BEFORE UPDATE ON app_user FOR EACH ROW EXECUTE FUNCTION harness_stale_update()");
    }
    try {
      try {
        coordinator.reconcile(token("limit-subject", "after@limit.test", "limitorg", "limit-managed", "limit.test"));
        throw new AssertionError("Expected persistent optimistic failure");
      } catch (Exception failure) {
        boolean stale = false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
          if (cause instanceof jakarta.persistence.OptimisticLockException || cause instanceof org.hibernate.StaleStateException) stale = true;
        }
        if (!stale) throw new AssertionError("Expected optimistic failure", failure);
      }
      try (Connection c = dataSource.getConnection(); var s = c.createStatement()) {
        try (var r = s.executeQuery("SELECT last_value, is_called FROM harness_update_attempts")) {
          r.next();
          if (!r.getBoolean(2) || r.getLong(1) != 3) throw new AssertionError("Expected three update attempts; observed " + (r.getBoolean(2) ? r.getLong(1) : 0));
        }
        try (var r = s.executeQuery("SELECT email FROM app_user WHERE subject = 'limit-subject'")) {
          if (!r.next() || !"before@limit.test".equals(r.getString(1))) throw new AssertionError("Failed update changed user");
        }
      }
    } finally {
      try (Connection c = dataSource.getConnection(); var s = c.createStatement()) {
        s.execute("DROP TRIGGER harness_stale_update ON app_user");
        s.execute("DROP FUNCTION harness_stale_update()");
        s.execute("DROP SEQUENCE harness_update_attempts");
      }
    }
  }
}
