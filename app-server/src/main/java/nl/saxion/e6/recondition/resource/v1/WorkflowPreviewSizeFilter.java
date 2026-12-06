package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.io.ByteArrayInputStream;
import java.io.IOException;

@Provider
@PreMatching
@Priority(Priorities.ENTITY_CODER)
public class WorkflowPreviewSizeFilter implements ContainerRequestFilter {
  private static final int MAX_BYTES = 1_048_576;

  @Override
  public void filter(ContainerRequestContext context) throws IOException {
    String path = context.getUriInfo().getPath();
    if (!"POST".equals(context.getMethod())
        || !(path.equals("/workflow-previews/replay") || path.equals("workflow-previews/replay"))) {
      return;
    }
    if (context.getLength() > MAX_BYTES) {
      context.abortWith(Response.status(413).build());
      return;
    }
    byte[] body = context.getEntityStream().readNBytes(MAX_BYTES + 1);
    if (body.length > MAX_BYTES) {
      context.abortWith(Response.status(413).build());
      return;
    }
    context.setEntityStream(new ByteArrayInputStream(body));
  }
}