package nl.saxion.e6.recondition.jaxrs;

import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.DuplicateEntryException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.utils.ExceptionUtil;
import org.slf4j.Logger;

/**
 * JAX-RS Exception mapper for building a customized error page in case of a
 * WebApplicationException, i.e. any JAX-RS exception thrown from the API layer..
 *
 * @author Jaap.Reitsma
 */
@Provider
public class BusinessExceptionMapper implements ExceptionMapper<BusinessException> {

  @Inject private Logger log;

  /** Capture the cause of the exception and generate a proper HTTP status. */
  @Override
  public Response toResponse(BusinessException e) {
    Response rsp = null;
    String[] msgs = ExceptionUtil.unwindExceptionMessage(null, e);
    Response.StatusType status = Response.Status.INTERNAL_SERVER_ERROR;
    if (e instanceof BadRequestException) {
      status = Response.Status.BAD_REQUEST;
    } else if (e instanceof NotFoundException) {
      status = Response.Status.NOT_FOUND;
    } else if (e instanceof DuplicateEntryException) {
      status = Response.Status.CONFLICT;
    } else {
      status = ExtendedStatus.UNPROCESSIBLE_ENTITY;
    }
    ErrorResponse err = new ErrorResponse(status, e.getVendorCode(), String.join(" - ", msgs));
    rsp = Response.status(status).type(MediaType.APPLICATION_JSON).entity(err).build();
    // Log message only
    String[] excs = ExceptionUtil.unwindException(null, e);
    log.error(String.join("\n\tCaused by: ", excs));
    return rsp;
  }
}
