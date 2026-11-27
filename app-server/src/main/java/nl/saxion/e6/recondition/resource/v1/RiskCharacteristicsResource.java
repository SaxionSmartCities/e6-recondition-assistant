package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import nl.saxion.e6.recondition.service.RiskCharacteristicService;

@Path("/")
@RequestScoped
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class RiskCharacteristicsResource {
    @Inject
    private RiskCharacteristicService service;

    public record RiskInput(String code, String characteristic, String potentialHazard, String example) {
    }

    public record OverrideInput(String action) {
    }

    @GET
    @Path("risk-characteristics")
    @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
    public Response list() {
        return Response.ok(service.list()).build();
    }

    @GET
    @Path("risk-characteristics/{id}")
    @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
    public Response get(@PathParam("id") Long id) {
        return Response.ok(service.get(id)).build();
    }

    @POST
    @Path("risk-characteristics")
    @RolesAllowed("administrator")
    public Response create(RiskInput input, @Context UriInfo uriInfo) {
        requireInput(input);
        var risk = service.create(input.code(), input.characteristic(), input.potentialHazard(), input.example());
        return Response.created(uriInfo.getAbsolutePathBuilder().path(risk.id().toString()).build())
                .entity(risk).build();
    }

    @PUT
    @Path("risk-characteristics/{id}")
    @RolesAllowed("administrator")
    public Response update(@PathParam("id") Long id, RiskInput input) {
        requireInput(input);
        return Response.ok(service.update(id, input.code(), input.characteristic(), input.potentialHazard(), input.example())).build();
    }

    @DELETE
    @Path("risk-characteristics/{id}")
    @RolesAllowed("administrator")
    public Response delete(@PathParam("id") Long id) {
        service.delete(id);
        return Response.noContent().build();
    }

    @GET
    @Path("device-families/{familyId}/risk-characteristics")
    @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
    public Response listFamily(@PathParam("familyId") Long familyId) {
        return Response.ok(service.listFamily(familyId)).build();
    }

    @PUT
    @Path("device-families/{familyId}/risk-characteristics/{riskId}")
    @RolesAllowed("administrator")
    public Response associateFamily(@PathParam("familyId") Long familyId, @PathParam("riskId") Long riskId) {
        service.associateFamily(familyId, riskId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("device-families/{familyId}/risk-characteristics/{riskId}")
    @RolesAllowed("administrator")
    public Response disassociateFamily(@PathParam("familyId") Long familyId, @PathParam("riskId") Long riskId) {
        service.disassociateFamily(familyId, riskId);
        return Response.noContent().build();
    }

    @GET
    @Path("device-types/{typeId}/risk-characteristic-overrides")
    @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
    public Response listOverrides(@PathParam("typeId") Long typeId) {
        return Response.ok(service.listOverrides(typeId)).build();
    }

    @PUT
    @Path("device-types/{typeId}/risk-characteristic-overrides/{riskId}")
    @RolesAllowed("administrator")
    public Response setOverride(@PathParam("typeId") Long typeId, @PathParam("riskId") Long riskId, OverrideInput input) {
        RiskCharacteristicOverrideAction action;
        try {
            action = RiskCharacteristicOverrideAction.valueOf(input == null ? "" : input.action());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException("Action must be INCLUDE or EXCLUDE");
        }
        service.setOverride(typeId, riskId, action);
        return Response.noContent().build();
    }

    @DELETE
    @Path("device-types/{typeId}/risk-characteristic-overrides/{riskId}")
    @RolesAllowed("administrator")
    public Response removeOverride(@PathParam("typeId") Long typeId, @PathParam("riskId") Long riskId) {
        service.removeOverride(typeId, riskId);
        return Response.noContent().build();
    }

    @GET
    @Path("device-types/{typeId}/applicable-risk-characteristics")
    @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
    public Response applicable(@PathParam("typeId") Long typeId) {
        return Response.ok(service.resolveEffective(typeId)).build();
    }

    private static void requireInput(RiskInput input) {
        if (input == null) {
            throw new BadRequestException("A risk characteristic is required");
        }
    }
}