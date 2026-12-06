package nl.saxion.e6.recondition.resource.v1;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.WorkflowPreviewsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowPreviewRequest;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.service.preview.WorkflowPreviewService;
import org.slf4j.Logger;

@RequestScoped
public class WorkflowPreviewsResource implements WorkflowPreviewsApi {
  @Inject WorkflowPreviewService service;
  @Inject ObjectMapper mapper;
  @Inject Logger logger;

  @Override
  @RolesAllowed({"supervisor", "administrator"})
  public Response createWorkflowPreview(Long deviceTypeId) {
    try {
      return Response.ok(service.create(deviceTypeId)).build();
    } catch (NotAuthorizedException e) {
      return Response.status(401).build();
    } catch (ForbiddenException e) {
      return Response.status(403).build();
    } catch (NotFoundException e) {
      return Response.status(404).build();
    } catch (IllegalArgumentException e) {
      return Response.status(422).build();
    } catch (Exception e) {
      logger.error("Preview creation failed", e);
      return Response.serverError().build();
    }
  }

  @Override
  @RolesAllowed({"supervisor", "administrator"})
  @BoundedPreviewRequest
  @POST
  @Path("/workflow-previews/replay")
  @Consumes("application/json")
  @Produces("application/json")
  public Response replayWorkflowPreview(WorkflowPreviewRequest request) {
    try {
      var converted = request == null ? null : new WorkflowPreviewService.Request(request.getToken(),
          request.getEvents() == null ? null : request.getEvents().stream()
              .map(event -> mapper.convertValue(event, WorkflowPreviewService.Event.class)).toList());
      return Response.ok(service.execute(converted)).build();
    } catch (NotAuthorizedException e) {
      return Response.status(401).build();
    } catch (ForbiddenException e) {
      return Response.status(403).build();
    } catch (BadRequestException | IllegalArgumentException e) {
      return Response.status(400).build();
    } catch (Exception e) {
      logger.error("Preview replay failed", e);
      return Response.serverError().build();
    }
  }
}