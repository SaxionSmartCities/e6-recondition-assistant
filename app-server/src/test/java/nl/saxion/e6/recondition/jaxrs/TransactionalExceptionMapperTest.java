package nl.saxion.e6.recondition.jaxrs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.TransactionalException;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class TransactionalExceptionMapperTest {

  @Mock private Logger logger;

  @InjectMocks private TransactionalExceptionMapper mapper;

  @Test
  void testToResponse_SecurityException() {
    SecurityException securityException = new SecurityException("Access denied");
    TransactionalException txException =
        new TransactionalException("Transaction failed", securityException);

    Response response = mapper.toResponse(txException);

    assertEquals(Response.Status.FORBIDDEN.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertTrue(response.getEntity() instanceof ErrorResponse);
  }

  @Test
  void testToResponse_WebApplicationException() {
    WebApplicationException webAppException =
        new WebApplicationException("Not Authorized", Response.Status.UNAUTHORIZED);
    TransactionalException txException =
        new TransactionalException("Transaction failed", webAppException);

    Response response = mapper.toResponse(txException);

    assertEquals(Response.Status.UNAUTHORIZED.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertTrue(response.getEntity() instanceof ErrorResponse);
  }

  @Test
  void testToResponse_ConstraintViolationException() {
    ConstraintViolationException cve =
        new ConstraintViolationException("Invalid input", Collections.emptySet());
    TransactionalException txException =
        new TransactionalException("Transaction failed", cve);

    Response response = mapper.toResponse(txException);

    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertTrue(response.getEntity() instanceof ErrorResponse);
  }

  @Test
  void testToResponse_OptimisticLockException() {
    OptimisticLockException ole = new OptimisticLockException("Row updated by another transaction");
    RuntimeException wrapper = new RuntimeException("DB update error", ole);
    TransactionalException txException =
        new TransactionalException("Transaction failed", wrapper);

    Response response = mapper.toResponse(txException);

    assertEquals(Response.Status.CONFLICT.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertTrue(response.getEntity() instanceof ErrorResponse);
  }

  @Test
  void testToResponse_GenericInternalServerError() {
    RuntimeException genericException = new RuntimeException("Unexpected error");
    TransactionalException txException =
        new TransactionalException("Transaction failed", genericException);

    Response response = mapper.toResponse(txException);

    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertTrue(response.getEntity() instanceof ErrorResponse);
  }
}
