package nl.saxion.e6.recondition.testharness;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Status;
import jakarta.transaction.UserTransaction;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Set;
import javax.sql.DataSource;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.security.AppSecurityIdentity;
import nl.saxion.e6.recondition.security.SecurityIdentityHolder;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import nl.saxion.e6.recondition.service.PublicationConflictException;
import nl.saxion.e6.recondition.service.PublicationImpactService;
import org.eclipse.microprofile.jwt.JsonWebToken;

/** Only package this class into an isolated, loopback-bound test deployment. */
@WebServlet("/publication-transaction-test")
public class PublicationTransactionHarnessServlet extends HttpServlet {
  @Inject SecurityIdentityHolder holder;
  @Inject EntityManager em;
  @Inject PublicationImpactService impact;
  @Inject ConfigurationWriteService writer;
  @Resource UserTransaction transaction;
  @Resource(lookup = "java:jboss/datasources/RA") DataSource dataSource;

  @Override protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
    try {
      JsonWebToken token = (JsonWebToken) Proxy.newProxyInstance(getClass().getClassLoader(),
          new Class<?>[] {JsonWebToken.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getName", "getSubject" -> "a";
            case "getIssuer" -> "i";
            case "getGroups" -> Set.of("ADMINISTRATOR");
            default -> null;
          });
      holder.setSecurityIdentity(new AppSecurityIdentity(token, em.find(User.class, 101L)));
      var first = impact.calculate(102L);
      if (first.candidateId() != 102L || first.fingerprint().length() != 64) throw new AssertionError("Invalid review");
      assertState("101:PUBLISHED,102:DRAFT,103:DRAFT");
      response.getWriter().println("PASS genuine review " + first.fingerprint());

      writer.publish(101L, 102L, first.candidateRevision(), first.fingerprint(), true);
      assertState("101:RETIRED,102:PUBLISHED,103:DRAFT");
      response.getWriter().println("PASS committed publication and retirement");

      var second = impact.calculate(103L);
      transaction.begin();
      try {
        writer.publish(101L, 103L, second.candidateRevision(), second.fingerprint(), true);
      } finally {
        transaction.rollback();
      }
      assertState("101:RETIRED,102:PUBLISHED,103:DRAFT");
      response.getWriter().println("PASS forced outer rollback");

      var updated = writer.updateVersionSettings(103L, second.candidateRevision(), null, false);
      if (updated.recordVersion() == second.candidateRevision()) throw new AssertionError("Draft revision did not change");
      try {
        writer.publish(101L, 103L, second.candidateRevision(), second.fingerprint(), true);
        throw new AssertionError("Stale review accepted");
      } catch (PublicationConflictException expected) {
        if (expected.code() != PublicationConflictException.Code.STALE_REPORT) throw expected;
      }
      assertState("101:RETIRED,102:PUBLISHED,103:DRAFT");
      response.getWriter().println("PASS stale rejection");
    } catch (Throwable failure) {
      try { if (transaction.getStatus() != Status.STATUS_NO_TRANSACTION) transaction.rollback(); } catch (Exception ignored) { }
      response.setStatus(500);
      failure.printStackTrace(response.getWriter());
    }
  }

  private void assertState(String expected) throws Exception {
    try (var connection = dataSource.getConnection(); var statement = connection.createStatement();
         var rows = statement.executeQuery("SELECT string_agg(id || ':' || status, ',' ORDER BY id) FROM configuration_version WHERE id IN (101,102,103)")) {
      if (!rows.next() || !expected.equals(rows.getString(1))) throw new AssertionError("Unexpected committed publication state");
    }
  }
}