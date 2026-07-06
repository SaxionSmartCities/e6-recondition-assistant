package nl.saxion.e6.recondition.jaxrs;

import jakarta.inject.Inject;
import jakarta.ws.rs.ServerErrorException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.utils.ExceptionUtil;
import org.slf4j.Logger;

/**
 * JAX-RS Exception mapper for building a customized error page in case of a
 * WebApplicationException, i.e. any JAX-RS exception thrown from the API layer..
 *
 * @author Jaap.Reitsma
 */
@Provider
public class WebApplicationExceptionMapper implements ExceptionMapper<WebApplicationException> {

  @Inject private Logger log;

  @Inject private BusinessExceptionMapper businessExceptionMapper;

  /** Capture the cause of the exception and generate a proper HTTP status. */
  @SuppressWarnings("resource")
  @Override
  public Response toResponse(WebApplicationException e) {
    Response rsp = null;
    if (e.getCause() instanceof BusinessException) {
      rsp = businessExceptionMapper.toResponse((BusinessException) e.getCause());
    } else {
      Throwable t = e;
      String errorCode = null;
      Response.StatusType status = e.getResponse().getStatusInfo();
      String[] msgs = ExceptionUtil.unwindExceptionMessage(null, t);
      ErrorResponse err = new ErrorResponse(status, errorCode, String.join(" - ", msgs));
      rsp = Response.status(status).type(MediaType.APPLICATION_JSON).entity(err).build();
      if (e instanceof ServerErrorException || status == Response.Status.INTERNAL_SERVER_ERROR) {
        // Log stackdump
        log.error("Server error", t);
      } else {
        // Log message only
        String[] excs = ExceptionUtil.unwindException(null, t);
        log.error(String.join("\n\tCaused by: ", excs));
      }
    }
    return rsp;
  }
}
