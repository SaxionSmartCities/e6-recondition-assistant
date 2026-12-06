package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WorkflowPreviewSizeFilterTest {
  private ContainerRequestContext previewRequest() {
    var context = mock(ContainerRequestContext.class);
    var uri = mock(UriInfo.class);
    when(context.getUriInfo()).thenReturn(uri);
    when(uri.getPath()).thenReturn("/workflow-previews/replay");
    when(context.getMethod()).thenReturn("POST");
    return context;
  }
  @Test
  void rejectsOversizedChunkedBodyAndPreservesBodyAtLimit() throws Exception {
    var filter = new WorkflowPreviewSizeFilter();
    var context = previewRequest();
    when(context.getLength()).thenReturn(-1);
    when(context.getEntityStream()).thenReturn(new ByteArrayInputStream(new byte[1_048_577]));
    filter.filter(context);
    var response = ArgumentCaptor.forClass(Response.class);
    verify(context).abortWith(response.capture());
    assertEquals(413, response.getValue().getStatus());
    verify(context, never()).setEntityStream(any());

    var allowed = previewRequest();
    when(allowed.getLength()).thenReturn(-1);
    when(allowed.getEntityStream()).thenReturn(new ByteArrayInputStream(new byte[1_048_576]));
    filter.filter(allowed);
    var stream = ArgumentCaptor.forClass(java.io.InputStream.class);
    verify(allowed).setEntityStream(stream.capture());
    assertEquals(1_048_576, stream.getValue().readAllBytes().length);
    verify(allowed, never()).abortWith(any());
  }

  @Test
  void rejectsOversizedDeclaredLengthWithoutReading() throws Exception {
    var context = previewRequest();
    when(context.getLength()).thenReturn(1_048_577);
    new WorkflowPreviewSizeFilter().filter(context);
    verify(context).abortWith(any());
    verify(context, never()).getEntityStream();
  }

  @Test
  void ignoresOtherRoutes() throws Exception {
    var context = previewRequest();
    when(context.getUriInfo().getPath()).thenReturn("/jobs");
    new WorkflowPreviewSizeFilter().filter(context);
    verify(context, never()).getEntityStream();
    verify(context, never()).abortWith(any());
  }
}