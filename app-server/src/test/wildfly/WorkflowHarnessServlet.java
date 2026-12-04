package nl.saxion.e6.recondition.testharness;

import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.persistence.EntityManager;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.security.AppSecurityIdentity;
import nl.saxion.e6.recondition.security.SecurityIdentityHolder;
import nl.saxion.e6.recondition.service.WorkflowAnswerOrchestrator;
import nl.saxion.e6.recondition.service.WorkflowApplicationService;
import org.eclipse.microprofile.jwt.JsonWebToken;

/** Only package this class into an isolated, loopback-bound test deployment. */
@WebServlet("/workflow-test-harness")
public class WorkflowHarnessServlet extends HttpServlet {
  @Inject SecurityIdentityHolder holder;
  @Inject EntityManager em;
  @Inject WorkflowApplicationService service;
  @Inject WorkflowAnswerOrchestrator answers;

  @Override protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
    try {
      var organization = Json.createObjectBuilder().add("org", Json.createObjectBuilder()
          .add("id", "org").add("domain", "org.test")
          .add("displayName", Json.createArrayBuilder().add("Org"))).build();
      JsonWebToken token = (JsonWebToken) Proxy.newProxyInstance(getClass().getClassLoader(),
          new Class<?>[] {JsonWebToken.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getName", "getSubject" -> "a";
            case "getIssuer" -> "i";
            case "getGroups" -> Set.of("operator");
            case "getClaim" -> switch ((String) args[0]) {
              case "email" -> "a@org.test";
              case "organization" -> organization;
              default -> null;
            };
            default -> null;
          });
      holder.setSecurityIdentity(new AppSecurityIdentity(token, em.find(User.class, 101L)));
      var start = service.start(101L, "harness-device", "harness-token");
      try {
        answers.answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS);
        throw new AssertionError("Answer unexpectedly succeeded");
      } catch (RuntimeException expected) {
        if (expected.getSuppressed().length != 0) throw new AssertionError("Failure recorder failed", expected);
        String message = expected.toString();
        for (Throwable cause = expected.getCause(); cause != null && cause != cause.getCause(); cause = cause.getCause()) message += " " + cause;
        if (!message.contains("harness injected answer failure")) throw new AssertionError("Unexpected failure: " + message, expected);
      }
      var state = service.read(start.jobId());
      if (!state.state().lifecycle().name().equals("FAILED") || state.history().size() != 2
          || !state.history().getFirst().type().equals("START")
          || !state.history().getLast().type().equals("FAILURE")
          || !start.state().cursor().equals(state.state().cursor())) throw new AssertionError("Rollback/FAILED state mismatch: " + state);
      response.setStatus(200);
      response.getWriter().println("PASS " + start.jobId() + " revision=" + state.state().revision());
    } catch (Throwable failure) {
      response.setStatus(500);
      failure.printStackTrace(response.getWriter());
    }
  }
}
