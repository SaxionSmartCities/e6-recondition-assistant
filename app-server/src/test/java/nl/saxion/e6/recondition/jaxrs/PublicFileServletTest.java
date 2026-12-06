package nl.saxion.e6.recondition.jaxrs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

class PublicFileServletTest {
    @TempDir Path root;
    private PublicFileServlet servlet;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private ByteArrayOutputStream body;

    @BeforeEach
    void setUp() throws Exception {
        servlet = new PublicFileServlet();
        Field field = PublicFileServlet.class.getDeclaredField("rootFolder");
        field.setAccessible(true);
        field.set(servlet, root.toString());
        ServletConfig config = mock(ServletConfig.class);
        ServletContext context = mock(ServletContext.class);
        when(config.getServletContext()).thenReturn(context);
        when(context.getMimeType(anyString())).thenReturn("text/plain");
        servlet.init(config);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        when(request.getDateHeader(anyString())).thenReturn(-1L);
        body = new ByteArrayOutputStream();
        when(response.getOutputStream()).thenReturn(new ServletOutputStream() {
            @Override public boolean isReady() { return true; }
            @Override public void setWriteListener(WriteListener listener) { }
            @Override public void write(int value) { body.write(value); }
        });
        Files.writeString(root.resolve("a+b.txt"), "hello");
        when(request.getPathInfo()).thenReturn("/a+b.txt");
    }

    @Test
    void servesFileAndHeadWithoutBody() throws Exception {
        servlet.doGet(request, response);
        assertEquals("hello", body.toString());
        verify(response).setContentLengthLong(5);
        verify(response).setContentType("text/plain");
        body.reset();
        servlet.doHead(request, response);
        assertEquals("", body.toString());
    }

    @Test
    void validatesConditionalRequestsAndPrecedence() throws Exception {
        servlet.doGet(request, response);
        ArgumentCaptor<String> etag = ArgumentCaptor.forClass(String.class);
        verify(response).setHeader(eq("ETag"), etag.capture());
        reset(response);
        when(request.getHeader("If-None-Match")).thenReturn("\"other\", " + etag.getValue().substring(2));
        servlet.doGet(request, response);
        verify(response).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        verify(response, never()).getOutputStream();

        reset(response);
        when(response.getOutputStream()).thenReturn(mock(ServletOutputStream.class));
        when(request.getHeader("If-None-Match")).thenReturn("\"different\"");
        when(request.getDateHeader("If-Modified-Since")).thenReturn(Long.MAX_VALUE);
        clearInvocations(request);
        servlet.doGet(request, response);
        verify(response, never()).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        verify(request, never()).getDateHeader("If-Modified-Since");

        reset(response);
        when(request.getHeader("If-None-Match")).thenReturn(null);
        servlet.doGet(request, response);
        verify(response).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
    }

    @Test
    void rejectsMissingDirectoriesAndTraversal() throws Exception {
        for (String path : new String[] {null, "/", "/missing", "/../secret", "/..\\secret"}) {
            when(request.getPathInfo()).thenReturn(path);
            servlet.doGet(request, response);
            verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
            reset(response);
        }
    }

    @Test
    void rejectsSymlinksOutsideRoot() throws Exception {
        Path outside = Files.createTempFile(root.getParent(), "public-file-outside", ".txt");
        try {
            try {
                Files.createSymbolicLink(root.resolve("link"), outside);
            } catch (UnsupportedOperationException | IOException | SecurityException e) {
                org.junit.jupiter.api.Assumptions.abort("Symbolic links unavailable: " + e);
            }
            when(request.getPathInfo()).thenReturn("/link");
            servlet.doGet(request, response);
            verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
        } finally {
            Files.deleteIfExists(outside);
        }
    }
}
