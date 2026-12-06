package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.WorkflowPreviewsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowPreviewRequest;
import nl.saxion.e6.recondition.config.RestApplication;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.service.preview.WorkflowPreviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class WorkflowPreviewsResourceTest {
  private final WorkflowPreviewsResource resource = new WorkflowPreviewsResource();
  private final ObjectMapper mapper = new ObjectMapper();

  @BeforeEach
  void setup() {
    resource.service = mock(WorkflowPreviewService.class);
    resource.mapper = mapper;
    resource.logger = mock(Logger.class);
  }

  @Test
  void createsAndMapsReplayRequest() throws Exception {
    var created = new WorkflowPreviewService.Created("signed", null, null);
    when(resource.service.create(7L)).thenReturn(created);
    var response = resource.createWorkflowPreview(7L);
    assertEquals(200, response.getStatus());
    assertSame(created, response.getEntity());
    assertEquals("signed", mapper.valueToTree(response.getEntity()).get("token").asText());

    var request = mapper.readValue("""
        {"token":"signed","events":[{"type":"ANSWER","cursor":{"occurrenceId":"section","ruleId":"rule"},"outcome":"PASS"}]}
        """, WorkflowPreviewRequest.class);
    var expected = new WorkflowPreviewService.Request("signed", List.of(new WorkflowPreviewService.Event(
        WorkflowPreviewService.EventType.ANSWER, new WorkflowCursor("section", "rule"),
        WorkflowExecution.Outcome.PASS, null, null, null)));
    var result = mock(nl.saxion.e6.recondition.service.preview.WorkflowPreviewReplay.Result.class);
    when(resource.service.execute(expected)).thenReturn(result);
    response = resource.replayWorkflowPreview(request);
    assertEquals(200, response.getStatus());
    assertSame(result, response.getEntity());
    verify(resource.service).execute(expected);
  }

  @Test
  void mapsAuthorizationAndFailuresWithoutLeakingMessages() throws Exception {
    when(resource.service.create(1L)).thenThrow(new NotAuthorizedException("Bearer"))
        .thenThrow(new ForbiddenException()).thenThrow(new NotFoundException("secret"))
        .thenThrow(new IllegalArgumentException("secret")).thenThrow(new IllegalStateException("secret"));
    for (int status : List.of(401, 403, 404, 422, 500)) {
      var response = resource.createWorkflowPreview(1L);
      assertEquals(status, response.getStatus());
      assertNull(response.getEntity());
    }
    when(resource.service.execute(any())).thenThrow(new NotAuthorizedException("Bearer"))
        .thenThrow(new ForbiddenException()).thenThrow(new BadRequestException("invalid token"))
        .thenThrow(new BadRequestException("stale cursor")).thenThrow(new IllegalStateException("secret"));
    var request = mapper.readValue("{\"token\":\"x\",\"events\":[]}", WorkflowPreviewRequest.class);
    for (int status : List.of(401, 403, 400, 400, 500)) {
      var response = resource.replayWorkflowPreview(request);
      assertEquals(status, response.getStatus());
      assertNull(response.getEntity());
    }
  }

  @Test
  void generatedRoutesAndBindingsAreRegistered() throws Exception {
    var create = WorkflowPreviewsApi.class.getMethod("createWorkflowPreview", Long.class);
    var replay = WorkflowPreviewsResource.class.getMethod("replayWorkflowPreview", WorkflowPreviewRequest.class);
    assertEquals("/device-types/{deviceTypeId}/workflow-previews", create.getAnnotation(Path.class).value());
    assertNotNull(create.getAnnotation(POST.class));
    assertEquals("/workflow-previews/replay", replay.getAnnotation(Path.class).value());
    assertNotNull(replay.getAnnotation(POST.class));
    assertNotNull(replay.getAnnotation(BoundedPreviewRequest.class));
    assertArrayEquals(new String[] {"supervisor", "administrator"}, replay.getAnnotation(RolesAllowed.class).value());
    assertNotNull(WorkflowPreviewsResource.class.getMethod("createWorkflowPreview", Long.class).getAnnotation(RolesAllowed.class));
    assertTrue(new RestApplication().getClasses().containsAll(List.of(WorkflowPreviewsResource.class, WorkflowPreviewSizeFilter.class)));
  }
}