package nl.saxion.e6.recondition.testharness;

import jakarta.annotation.Resource;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.UserTransaction;
import java.io.IOException;
import javax.sql.DataSource;

/** Packaged only in the disposable integration-test deployment. */
@WebServlet("/migration-test-harness")
public class MigrationHarnessServlet extends HttpServlet {
  @Resource(lookup = "java:jboss/datasources/RA") DataSource dataSource;
  @Resource UserTransaction transaction;

  @Override
  protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
    boolean rollback = "rollback".equals(request.getParameter("action"));
    try {
      transaction.begin();
      try (var connection = dataSource.getConnection();
          var statement = connection.createStatement()) {
        int id = rollback ? 2 : 1;
        statement.executeUpdate("INSERT INTO harness_parent VALUES (" + id + ")");
        statement.executeUpdate("INSERT INTO harness_child VALUES (" + id + ", " + id + ")");
      }
      if (rollback) {
        transaction.rollback();
      } else {
        transaction.commit();
      }
      response.getWriter().println("PASS");
    } catch (Exception failure) {
      try {
        transaction.rollback();
      } catch (Exception ignored) {
        failure.addSuppressed(ignored);
      }
      response.setStatus(500);
      failure.printStackTrace(response.getWriter());
    }
  }
}