package nl.saxion.e6.recondition.jaxrs;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;

/**
 * Error handler of the last resort. Used to get a JSON response even for status codes like 401 or
 * 403, which may not be handled by RestEasy or are handled by the container.
 *
 * @author Jaap Reitsma
 */
@WebServlet(urlPatterns = "/error-handler-servlet")
public class ErrorHandlerServlet extends HttpServlet {

  @Serial private static final long serialVersionUID = -5098663689536882162L;

  @Override
  protected void service(HttpServletRequest request, HttpServletResponse response)
      throws ServletException, IOException {
    int statusCode = response.getStatus();

    if (statusCode >= 200 && statusCode <= 399) {
      super.service(request, response);
    } else {
      response.setContentType(MediaType.APPLICATION_JSON);
      ErrorResponse rsp = new ErrorResponse(Response.Status.fromStatusCode(statusCode));
      PrintWriter writer = response.getWriter();
      writer.write(rsp.stringify());
    }
  }
}
