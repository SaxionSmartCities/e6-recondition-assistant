package nl.saxion.e6.recondition.resource.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import java.util.Set;
import nl.saxion.e6.recondition.api.v1.RulesApi;
import nl.saxion.e6.recondition.service.ConfigurationReadService;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;

@RequestScoped
public class RulesResource implements RulesApi {
  @Inject private ConfigurationReadService configurationReadService;
  @Inject private ConfigurationWriteService configurationWriteService;

  @Override
  public Response listRules(String scope, Long organizationId, Long deviceFamilyId, String ruleType, Boolean includeRetired) {
    if ((scope != null && !Set.of("GLOBAL", "ORGANIZATION").contains(scope))
        || (organizationId != null && organizationId <= 0)
        || (deviceFamilyId != null && deviceFamilyId <= 0)
        || (ruleType != null
            && !Set.of("SAFETY_GATE", "INSPECTION_POINT", "APPROVED_ACTION").contains(ruleType))) {
      return Response.status(Response.Status.BAD_REQUEST).build();
    }
    return Response.ok(configurationReadService.listRules(scope, organizationId, deviceFamilyId, ruleType, includeRetired))
        .build();
  }

  @Override
  public Response deleteRule(Long ruleId) {
    if (ruleId == null || ruleId <= 0) {
      return Response.status(Response.Status.BAD_REQUEST).build();
    }
    configurationWriteService.deleteRule(ruleId);
    return Response.noContent().build();
  }
}