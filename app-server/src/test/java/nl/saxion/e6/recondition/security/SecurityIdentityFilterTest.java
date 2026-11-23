package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import nl.saxion.e6.recondition.jaxrs.ErrorResponse;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SecurityIdentityFilterTest {
  @Mock private SecurityIdentityFactory factory;
  @Mock private ContainerRequestContext context;
  @InjectMocks private SecurityIdentityFilter filter;

  @Test
  void missingOrganizationHasActionableResponse() {
    InvalidTokenClaimsException exception = org.junit.jupiter.api.Assertions.assertThrows(
        InvalidTokenClaimsException.class,
        () -> new KeycloakJwtUserMapper().extractOrganization(mock(JsonWebToken.class)));
    doThrow(exception).when(factory).createSecurityIdentity();

    filter.filter(context);

    Response response = capturedResponse();
    assertEquals(401, response.getStatus());
    assertEquals(MediaType.APPLICATION_JSON_TYPE, response.getMediaType());
    assertEquals("Bearer error=\"invalid_token\"", response.getHeaderString("WWW-Authenticate"));
    ErrorResponse error = (ErrorResponse) response.getEntity();
    assertEquals("MISSING_ORGANIZATION", error.getErrorCode());
    assertEquals("Your account has no organization. Please contact your administrator.", error.getMessage());
  }

  @Test
  void otherInvalidClaimsDoNotExposeTokenContents() {
    doThrow(new InvalidTokenClaimsException("secret claim contents"))
        .when(factory).createSecurityIdentity();

    filter.filter(context);

    ErrorResponse error = (ErrorResponse) capturedResponse().getEntity();
    assertEquals("INVALID_TOKEN_CLAIMS", error.getErrorCode());
    assertEquals("Your account information is invalid. Please contact your administrator.", error.getMessage());
  }

  private Response capturedResponse() {
    ArgumentCaptor<Response> captor = ArgumentCaptor.forClass(Response.class);
    verify(context).abortWith(captor.capture());
    return captor.getValue();
  }
}