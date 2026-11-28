package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import nl.saxion.e6.recondition.api.v1.RiskManagementApi;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicInput;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideInput;
import nl.saxion.e6.recondition.mapping.RiskCharacteristicMapper;
import nl.saxion.e6.recondition.service.RiskCharacteristicService;

@RequestScoped
public class RiskCharacteristicsResource implements RiskManagementApi {
  @Inject private RiskCharacteristicService service;
  @Inject private RiskCharacteristicMapper mapper;
  @Context private UriInfo uriInfo;

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  public Response listRiskManagementCharacteristics() {
    return Response.ok(mapper.mapRisks(service.list())).build();
  }

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  public Response getRiskManagementCharacteristic(Long id) {
    return Response.ok(mapper.map(service.get(id))).build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response createRiskManagementCharacteristic(RiskCharacteristicInput input) {
    requireInput(input);
    var risk = service.create(input.getCode(), input.getCharacteristic(), input.getPotentialHazard(), input.getExample());
    return Response.created(uriInfo.getAbsolutePathBuilder().path(risk.id().toString()).build())
        .entity(mapper.map(risk)).build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response updateRiskManagementCharacteristic(Long id, RiskCharacteristicInput input) {
    requireInput(input);
    return Response.ok(mapper.map(service.update(id, input.getCode(), input.getCharacteristic(), input.getPotentialHazard(), input.getExample()))).build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response deleteRiskManagementCharacteristic(Long id) {
    service.delete(id);
    return Response.noContent().build();
  }

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  public Response listRiskManagementFamilyCharacteristics(Long familyId) {
    return Response.ok(mapper.mapRisks(service.listFamily(familyId))).build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response associateRiskManagementFamilyCharacteristic(Long familyId, Long riskId) {
    service.associateFamily(familyId, riskId);
    return Response.noContent().build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response disassociateRiskManagementFamilyCharacteristic(Long familyId, Long riskId) {
    service.disassociateFamily(familyId, riskId);
    return Response.noContent().build();
  }

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  public Response listRiskManagementTypeOverrides(Long typeId) {
    return Response.ok(mapper.mapOverrides(service.listOverrides(typeId))).build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response setRiskManagementTypeOverride(Long typeId, Long riskId, RiskCharacteristicOverrideInput input) {
    if (input == null || input.getAction() == null) {
      throw new BadRequestException("Action must be INCLUDE or EXCLUDE");
    }
    var action = mapper.map(input.getAction());
    service.setOverride(typeId, riskId, action);
    return Response.noContent().build();
  }

  @Override
  @RolesAllowed("administrator")
  public Response removeRiskManagementTypeOverride(Long typeId, Long riskId) {
    service.removeOverride(typeId, riskId);
    return Response.noContent().build();
  }

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  public Response listRiskManagementApplicableCharacteristics(Long typeId) {
    return Response.ok(mapper.mapRisks(service.resolveEffective(typeId))).build();
  }

  private static void requireInput(RiskCharacteristicInput input) {
    if (input == null) {
      throw new BadRequestException("A risk characteristic is required");
    }
  }
}
