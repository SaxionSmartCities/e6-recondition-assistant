package nl.saxion.e6.recondition.api;

import jakarta.annotation.security.PermitAll;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.InternalServerErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.slf4j.Logger;

import java.util.Arrays;

@Path("/tests")
@RequestScoped
@PermitAll
// @Logging
public class TestsResource {
  @Inject private Logger log;
  @Inject
  private jakarta.ws.rs.core.SecurityContext securityContextRest;
  @Inject
  private jakarta.security.enterprise.SecurityContext securityContextEnterprise;

  @GET
  @Path("/rte")
  @Produces(MediaType.APPLICATION_JSON)
  public Response testRuntime() {
    throw new RuntimeException("This is a bug!");
  }

  @GET
  @Path("/400")
  @Produces(MediaType.APPLICATION_JSON)
  public Response badRequest() {
    throw new BadRequestException("This is a really bad request");
  }

  @GET
  @Path("/400cs")
  @Produces(MediaType.APPLICATION_JSON)
  public Response badRequestCustom() {
    throw new WebApplicationException(new Exception("This is a really bad request"));
  }

  @GET
  @Path("/404")
  @Produces(MediaType.APPLICATION_JSON)
  public Response notFound() {
    throw new NotFoundException("Can't find it!");
  }

  @GET
  @Path("/500")
  @Produces(MediaType.APPLICATION_JSON)
  public Response internalServerError() {
    throw new InternalServerErrorException(
        "Ok, this is bad, but at least I know myself it is a 500!");
  }

  @GET
  @Path("/security")
  @Produces(MediaType.APPLICATION_JSON)
  public Response securityException() {
    throw new SecurityException("You are not allowed to do this!");
  }

  @GET
  @Path("/check")
  @Produces(MediaType.APPLICATION_JSON)
  public Response check() {
    String name  = securityContextEnterprise.getCallerPrincipal().getName();
    var roles =  new String[] {"operator", "technician", "supervisor", "administrator", "service-worker"};
    var myRoles = Arrays.stream(roles)
            .filter (role -> securityContextEnterprise.isCallerInRole(role))
            .toList();
    log.debug("Enterprise: User: {}, roles[{}]", name, String.join(", ", myRoles));

    name  = securityContextRest.getUserPrincipal().getName();
    myRoles = Arrays.stream(roles)
            .filter (role -> securityContextRest.isUserInRole(role))
            .toList();

    log.debug("REST: User: {}, roles[{}]", name, String.join(", ", myRoles));
    return Response.ok().build();
  }
}
