package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;
import java.net.URI;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.RiskManagementApi;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristic;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicInput;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverride;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideInput;
import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import nl.saxion.e6.recondition.mapping.RiskCharacteristicMapper;
import nl.saxion.e6.recondition.service.RiskCharacteristicService;
import nl.saxion.e6.recondition.service.RiskCharacteristicService.OverrideData;
import nl.saxion.e6.recondition.service.RiskCharacteristicService.RiskData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mapstruct.factory.Mappers;

@ExtendWith(MockitoExtension.class)
class RiskCharacteristicsResourceTest {
  @Mock private RiskCharacteristicService service;
  @Mock private UriInfo uriInfo;
  @Spy private RiskCharacteristicMapper mapper = Mappers.getMapper(RiskCharacteristicMapper.class);
  @InjectMocks private RiskCharacteristicsResource resource;

  private final RiskData risk = new RiskData(7L, "R1", "Sharp", "Cut", "Blade");
  private final RiskCharacteristic apiRisk = new RiskCharacteristic("R1", "Sharp", 7L).potentialHazard("Cut").example("Blade");
  private final RiskCharacteristicInput input = new RiskCharacteristicInput("R1", "Sharp").potentialHazard("Cut").example("Blade");

  @Test
  void implementsContractAndDeclaresSecurityPolicies() throws Exception {
    assertTrue(RiskManagementApi.class.isAssignableFrom(RiskCharacteristicsResource.class));
    for (var method : RiskManagementApi.class.getDeclaredMethods()) {
      var implementation = RiskCharacteristicsResource.class.getMethod(method.getName(), method.getParameterTypes());
      if (method.getName().startsWith("list") || method.getName().startsWith("get")) {
        assertNotNull(implementation.getAnnotation(PermitAll.class), method.getName());
        assertNull(implementation.getAnnotation(RolesAllowed.class), method.getName());
      } else {
        assertNull(implementation.getAnnotation(PermitAll.class), method.getName());
        var roles = implementation.getAnnotation(RolesAllowed.class);
        assertNotNull(roles, method.getName());
        assertArrayEquals(new String[] {"administrator"}, roles.value(), method.getName());
      }
    }
  }

  @Test
  void readsDelegateAndReturnApiModels() {
    var risks = List.of(risk);
    var overrides = List.of(new OverrideData(risk, RiskCharacteristicOverrideAction.INCLUDE));
    when(service.list()).thenReturn(risks);
    when(service.get(7L)).thenReturn(risk);
    when(service.listFamily(2L)).thenReturn(risks);
    when(service.listOverrides(3L)).thenReturn(overrides);
    when(service.resolveEffective(3L)).thenReturn(risks);
    assertOk(resource.listRiskManagementCharacteristics(), List.of(apiRisk));
    assertOk(resource.getRiskManagementCharacteristic(7L), apiRisk);
    assertOk(resource.listRiskManagementFamilyCharacteristics(2L), List.of(apiRisk));
    assertOk(resource.listRiskManagementTypeOverrides(3L), List.of(new RiskCharacteristicOverride(apiRisk, nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideAction.INCLUDE)));
    assertOk(resource.listRiskManagementApplicableCharacteristics(3L), List.of(apiRisk));
  }

  @Test
  void mapsNullableFieldsAndBothOverrideActionsInOrder() {
    var withoutOptionalFields = new RiskData(8L, "R2", "Heat", null, null);
    var apiWithoutOptionalFields = new RiskCharacteristic("R2", "Heat", 8L);
    when(service.listOverrides(3L)).thenReturn(List.of(
        new OverrideData(risk, RiskCharacteristicOverrideAction.INCLUDE),
        new OverrideData(withoutOptionalFields, RiskCharacteristicOverrideAction.EXCLUDE)));

    assertOk(resource.listRiskManagementTypeOverrides(3L), List.of(
        new RiskCharacteristicOverride(apiRisk, nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideAction.INCLUDE),
        new RiskCharacteristicOverride(apiWithoutOptionalFields, nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideAction.EXCLUDE)));
  }

  @Test
  void createAndUpdateDelegateFieldsAndReturnEntities() {
    when(service.create("R1", "Sharp", "Cut", "Blade")).thenReturn(risk);
    when(service.update(7L, "R1", "Sharp", "Cut", "Blade")).thenReturn(risk);
    when(uriInfo.getAbsolutePathBuilder()).thenReturn(UriBuilder.fromUri("https://example.test/api/risk-characteristics"));
    Response created = resource.createRiskManagementCharacteristic(input);
    assertEquals(201, created.getStatus());
    assertEquals(apiRisk, created.getEntity());
    assertEquals(URI.create("https://example.test/api/risk-characteristics/7"), created.getLocation());
    assertOk(resource.updateRiskManagementCharacteristic(7L, input), apiRisk);
  }

  @Test
  void nullBodiesAreRejectedBeforeDelegation() {
    assertThrows(BadRequestException.class, () -> resource.createRiskManagementCharacteristic(null));
    assertThrows(BadRequestException.class, () -> resource.updateRiskManagementCharacteristic(7L, null));
    assertThrows(BadRequestException.class, () -> resource.setRiskManagementTypeOverride(3L, 7L, null));
    assertThrows(BadRequestException.class, () -> resource.setRiskManagementTypeOverride(3L, 7L, new RiskCharacteristicOverrideInput()));
    verifyNoInteractions(service, uriInfo);
  }

  @Test
  void mutationsDelegateAndReturnNoContent() {
    assertEquals(204, resource.deleteRiskManagementCharacteristic(7L).getStatus());
    assertEquals(204, resource.associateRiskManagementFamilyCharacteristic(2L, 7L).getStatus());
    assertEquals(204, resource.disassociateRiskManagementFamilyCharacteristic(2L, 7L).getStatus());
    for (var action : nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideAction.values()) {
      assertEquals(204, resource.setRiskManagementTypeOverride(3L, 7L, new RiskCharacteristicOverrideInput(action)).getStatus());
      verify(service).setOverride(3L, 7L, RiskCharacteristicOverrideAction.valueOf(action.name()));
    }
    assertEquals(204, resource.removeRiskManagementTypeOverride(3L, 7L).getStatus());
    verify(service).delete(7L);
    verify(service).associateFamily(2L, 7L);
    verify(service).disassociateFamily(2L, 7L);
    verify(service).removeOverride(3L, 7L);
  }

  private static void assertOk(Response response, Object entity) {
    assertEquals(200, response.getStatus());
    assertEquals(entity, response.getEntity());
  }
}
