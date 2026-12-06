package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import java.util.Set;
import nl.saxion.e6.recondition.api.v1.WorkflowJobsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowReviewHistory;
import nl.saxion.e6.recondition.api.v1.model.WorkflowReviewRequest;
import org.junit.jupiter.api.Test;

class WorkflowReviewContractTest {
  @Test
  void generatedEndpointAndJsonModelsMatchContract() throws Exception {
    var method = WorkflowJobsApi.class.getMethod("reviewWorkflowJob", String.class, WorkflowReviewRequest.class);
    assertNotNull(method.getAnnotation(POST.class));
    assertEquals("/workflow-jobs/{jobId}/review-decisions",
        WorkflowJobsApi.class.getAnnotation(Path.class).value() + method.getAnnotation(Path.class).value());
    var resourceMethod = WorkflowJobsResource.class.getMethod("reviewWorkflowJob", String.class, WorkflowReviewRequest.class);
    assertEquals(Set.of("technician", "supervisor", "administrator"),
        Set.of(resourceMethod.getAnnotation(RolesAllowed.class).value()));
    var json = new ObjectMapper();
    for (String decision : new String[] {"RESUME", "REPAIR", "SCRAP_DEVICE", "TERMINATE"}) {
      var request = json.readValue("{\"revision\":4,\"decision\":\"" + decision
          + "\",\"justification\":\"reason\"}", WorkflowReviewRequest.class);
      assertEquals(decision, request.getDecision().name());
    }
    assertThrows(Exception.class, () -> json.readValue(
        "{\"revision\":4,\"decision\":\"OTHER\",\"justification\":\"reason\"}", WorkflowReviewRequest.class));
    var history = new WorkflowReviewHistory().decision(WorkflowReviewHistory.DecisionEnum.REPAIR)
        .priority(WorkflowReviewHistory.PriorityEnum.NORMAL).issuer("issuer").subject("subject").justification("reason");
    var tree = json.readTree(json.writeValueAsString(history));
    assertEquals("REPAIR", tree.get("decision").asText());
    assertEquals("NORMAL", tree.get("priority").asText());
    assertEquals("issuer", tree.get("issuer").asText());
    assertEquals("subject", tree.get("subject").asText());
    assertEquals("reason", tree.get("justification").asText());
  }
}