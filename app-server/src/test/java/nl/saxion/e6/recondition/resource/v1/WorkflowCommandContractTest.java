package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import nl.saxion.e6.recondition.api.v1.WorkflowJobsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowCommandRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobState;
import org.junit.jupiter.api.Test;

class WorkflowCommandContractTest {
  @Test
  void generatedEndpointAndJsonModelsMatchContract() throws Exception {
    var method = WorkflowJobsApi.class.getMethod("commandWorkflowJob", String.class, WorkflowCommandRequest.class);
    assertNotNull(method.getAnnotation(POST.class));
    assertEquals("/workflow-jobs/{jobId}/commands",
        WorkflowJobsApi.class.getAnnotation(Path.class).value() + method.getAnnotation(Path.class).value());
    var json = new ObjectMapper();
    for (String command : new String[] {"HELP", "TECH_REVIEW", "HOLD", "RESUME", "GO_BACK", "TERMINATE", "UNDO"}) {
      var request = json.readValue("{\"revision\":4,\"cursor\":{\"occurrenceId\":\"s\",\"ruleId\":\"r\"},\"command\":\""
          + command + "\"}", WorkflowCommandRequest.class);
      assertEquals(command, request.getCommand().name());
    }
    var termination = json.readValue("{\"revision\":4,\"cursor\":{\"occurrenceId\":\"s\",\"ruleId\":\"r\"},\"command\":\"TERMINATE\",\"justification\":\"reason\"}", WorkflowCommandRequest.class);
    assertEquals("reason", termination.getJustification());
    assertThrows(Exception.class, () -> json.readValue(
        "{\"revision\":4,\"cursor\":{\"occurrenceId\":\"s\",\"ruleId\":\"r\"},\"command\":\"OTHER\"}",
        WorkflowCommandRequest.class));
    var state = new WorkflowJobState().escalationPriority(WorkflowJobState.EscalationPriorityEnum.URGENT);
    assertEquals("URGENT", json.readTree(json.writeValueAsString(state)).get("escalationPriority").asText());
  }
}