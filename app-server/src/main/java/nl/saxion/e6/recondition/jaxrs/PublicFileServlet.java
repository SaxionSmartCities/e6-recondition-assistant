package nl.saxion.e6.recondition.jaxrs;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/** Serves public files from the configured storage root in development. */
@PermitAll
@WebServlet(name = "PublicFileServlet", urlPatterns = "/files/*")
public class PublicFileServlet extends HttpServlet {
    @Inject @ConfigProperty(name = "nl.saxion.e6.recondition.fileStorageRoot")
    private String rootFolder;

    private Path root;

    @Override
    public void init() throws ServletException {
        try {
            root = Path.of(rootFolder).toRealPath();
        } catch (IOException | InvalidPathException | NullPointerException e) {
            throw new ServletException("Invalid file storage root", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        serve(request, response, false);
    }

    @Override
    protected void doHead(HttpServletRequest request, HttpServletResponse response) throws IOException {
        serve(request, response, true);
    }

    private void serve(HttpServletRequest request, HttpServletResponse response, boolean head)
            throws IOException {
        Path file;
        try {
            String path = request.getPathInfo();
            if (path == null || !path.startsWith("/") || path.length() == 1 || path.contains("\\")) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            Path relative = Path.of(path.substring(1));
            if (relative.isAbsolute() || !root.resolve(relative).normalize().startsWith(root)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            file = root.resolve(relative).toRealPath();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
        } catch (IOException | InvalidPathException | SecurityException e) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
        long modified = attributes.lastModifiedTime().toMillis();
        String etag = "W/\"" + Long.toHexString(attributes.size()) + "-"
                + Long.toHexString(modified) + "\"";
        response.setHeader("ETag", etag);
        response.setDateHeader("Last-Modified", modified);

        String ifNoneMatch = request.getHeader("If-None-Match");
        if (ifNoneMatch != null) {
            for (String candidate : ifNoneMatch.split(",")) {
                String value = candidate.trim();
                if ("*".equals(value) || value.equals(etag) || value.equals(etag.substring(2))) {
                    response.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
                    return;
                }
            }
        } else {
            try {
                long since = request.getDateHeader("If-Modified-Since");
                if (since >= 0 && modified / 1000 <= since / 1000) {
                    response.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
                    return;
                }
            } catch (IllegalArgumentException ignored) {
                // Invalid HTTP dates are ignored.
            }
        }

        String contentType = getServletContext().getMimeType(file.getFileName().toString());
        response.setContentType(contentType != null ? contentType : "application/octet-stream");
        response.setContentLengthLong(attributes.size());
        if (!head) {
            Files.copy(file, response.getOutputStream());
        }
    }
}
