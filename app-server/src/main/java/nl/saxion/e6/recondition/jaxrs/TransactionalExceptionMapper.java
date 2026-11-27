package nl.saxion.e6.recondition.jaxrs;

import jakarta.inject.Inject;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.TransactionalException;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.List;
import nl.saxion.e6.recondition.utils.ExceptionUtil;
import nl.saxion.e6.recondition.service.RiskCharacteristicService;
import org.slf4j.Logger;

/**
 * JAX-RS Exception mapper for building a customized error page in case of a
 * TransactionalException.
 *
 * @author Jaap.Reitsma
 */
@Provider
public class TransactionalExceptionMapper implements ExceptionMapper<TransactionalException> {

  @Inject private Logger log;

  /** Capture the cause of the exception and generate a proper HTTP status. */
  @Override
  public Response toResponse(TransactionalException e) {
    Response rsp = null;
    Throwable dspExc = e.getCause() != null ? e.getCause() : e;
    Response.StatusType status = null;
    if (RiskCharacteristicService.isDatabaseConflict(e)) {
      return Response.status(Response.Status.CONFLICT)
          .type(MediaType.APPLICATION_JSON)
          .entity(new ErrorResponse(Response.Status.CONFLICT, "Data conflicts with existing records"))
          .build();
    }
    if (dspExc instanceof SecurityException) {
      status = Response.Status.FORBIDDEN;
    } else if (dspExc instanceof WebApplicationException) {
      status = ((WebApplicationException) dspExc).getResponse().getStatusInfo().toEnum();
    } else if (dspExc instanceof ConstraintViolationException) {
      status = Response.Status.BAD_REQUEST;
    } else {
      List<Throwable> causes = ExceptionUtil.listCauses(e);
      if (causes.stream().anyMatch(t -> t instanceof OptimisticLockException)) {
        status = Response.Status.CONFLICT;
      } else if (causes.stream().anyMatch(t -> t instanceof WebApplicationException)) {
        status = causes.stream().filter(t -> t instanceof WebApplicationException)
            .map(t -> ((WebApplicationException) t).getResponse().getStatusInfo())
            .findFirst().orElse(Response.Status.INTERNAL_SERVER_ERROR);
      } else if (causes.stream().anyMatch(t -> t instanceof ConstraintViolationException)) {
        status = Response.Status.BAD_REQUEST;
      } else {
        status = Response.Status.INTERNAL_SERVER_ERROR;
      }
    }
    String[] msgs = ExceptionUtil.unwindExceptionMessage(null, dspExc);
    ErrorResponse err = new ErrorResponse(status, String.join(" - ", msgs));
    rsp = Response.status(status).type(MediaType.APPLICATION_JSON).entity(err).build();
    String[] excs = ExceptionUtil.unwindException(null, e);
    if (log != null) {
      log.error(String.join("\n\tCaused by: ", excs));
    }
    return rsp;
  }
}
