package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.net.URI;
import java.util.List;
import java.util.Set;

import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import nl.saxion.e6.recondition.resource.v1.RiskCharacteristicsResource.OverrideInput;
import nl.saxion.e6.recondition.resource.v1.RiskCharacteristicsResource.RiskInput;
import nl.saxion.e6.recondition.service.RiskCharacteristicService;
import nl.saxion.e6.recondition.service.RiskCharacteristicService.OverrideData;
import nl.saxion.e6.recondition.service.RiskCharacteristicService.RiskData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RiskCharacteristicsResourceTest {
    @Mock
    private RiskCharacteristicService service;
    @Mock
    private UriInfo uriInfo;
    @InjectMocks
    private RiskCharacteristicsResource resource;

    private final RiskData risk = new RiskData(7L, "R1", "Sharp", "Cut", "Blade");
    private final RiskInput input = new RiskInput("R1", "Sharp", "Cut", "Blade");

    @Test
    void declaresPathsMethodsRolesAndPathParameters() throws Exception {
        assertEquals("/", RiskCharacteristicsResource.class.getAnnotation(Path.class).value());
        assertEquals(List.of(MediaType.APPLICATION_JSON),
                List.of(RiskCharacteristicsResource.class.getAnnotation(Consumes.class).value()));
        assertEquals(List.of(MediaType.APPLICATION_JSON),
                List.of(RiskCharacteristicsResource.class.getAnnotation(Produces.class).value()));
        Set<String> readers = Set.of("operator", "technician", "supervisor", "administrator", "service-worker");
        Set<String> admins = Set.of("administrator");
        endpoint("list", GET.class, "risk-characteristics", readers, new Class<?>[]{});
        endpoint("get", GET.class, "risk-characteristics/{id}", readers, new Class<?>[]{Long.class}, "id");
        endpoint("create", POST.class, "risk-characteristics", admins, new Class<?>[]{RiskInput.class, UriInfo.class}, null, null);
        endpoint("update", PUT.class, "risk-characteristics/{id}", admins, new Class<?>[]{Long.class, RiskInput.class}, "id", null);
        endpoint("delete", DELETE.class, "risk-characteristics/{id}", admins, new Class<?>[]{Long.class}, "id");
        endpoint("listFamily", GET.class, "device-families/{familyId}/risk-characteristics", readers, new Class<?>[]{Long.class}, "familyId");
        endpoint("associateFamily", PUT.class, "device-families/{familyId}/risk-characteristics/{riskId}", admins, new Class<?>[]{Long.class, Long.class}, "familyId", "riskId");
        endpoint("disassociateFamily", DELETE.class, "device-families/{familyId}/risk-characteristics/{riskId}", admins, new Class<?>[]{Long.class, Long.class}, "familyId", "riskId");
        endpoint("listOverrides", GET.class, "device-types/{typeId}/risk-characteristic-overrides", readers, new Class<?>[]{Long.class}, "typeId");
        endpoint("setOverride", PUT.class, "device-types/{typeId}/risk-characteristic-overrides/{riskId}", admins, new Class<?>[]{Long.class, Long.class, OverrideInput.class}, "typeId", "riskId", null);
        endpoint("removeOverride", DELETE.class, "device-types/{typeId}/risk-characteristic-overrides/{riskId}", admins, new Class<?>[]{Long.class, Long.class}, "typeId", "riskId");
        endpoint("applicable", GET.class, "device-types/{typeId}/applicable-risk-characteristics", readers, new Class<?>[]{Long.class}, "typeId");
    }

    private static void endpoint(String name, Class<? extends Annotation> verb, String path,
                                 Set<String> roles, Class<?>[] types, String... params) throws Exception {
        Method method = RiskCharacteristicsResource.class.getMethod(name, types);
        assertEquals(path, method.getAnnotation(Path.class).value(), name);
        org.junit.jupiter.api.Assertions.assertNotNull(method.getAnnotation(verb), name);
        assertEquals(roles, Set.of(method.getAnnotation(RolesAllowed.class).value()), name);
        assertEquals(types.length, params.length, name);
        for (int i = 0; i < params.length; i++) {
            PathParam annotation = method.getParameters()[i].getAnnotation(PathParam.class);
            if (params[i] == null) {
                assertNull(annotation, name);
            } else {
                assertEquals(params[i], annotation.value(), name);
            }
        }
    }

    @Test
    void readsDelegateAndReturnServiceEntities() {
        var risks = List.of(risk);
        var overrides = List.of(new OverrideData(risk, RiskCharacteristicOverrideAction.INCLUDE));
        when(service.list()).thenReturn(risks);
        when(service.get(7L)).thenReturn(risk);
        when(service.listFamily(2L)).thenReturn(risks);
        when(service.listOverrides(3L)).thenReturn(overrides);
        when(service.resolveEffective(3L)).thenReturn(risks);
        assertOk(resource.list(), risks);
        assertOk(resource.get(7L), risk);
        assertOk(resource.listFamily(2L), risks);
        assertOk(resource.listOverrides(3L), overrides);
        assertOk(resource.applicable(3L), risks);
        verify(service).list();
        verify(service).get(7L);
        verify(service).listFamily(2L);
        verify(service).listOverrides(3L);
        verify(service).resolveEffective(3L);
    }

    @Test
    void createAndUpdateDelegateFieldsAndReturnEntities() {
        when(service.create("R1", "Sharp", "Cut", "Blade")).thenReturn(risk);
        when(service.update(7L, "R1", "Sharp", "Cut", "Blade")).thenReturn(risk);
        when(uriInfo.getAbsolutePathBuilder()).thenReturn(UriBuilder.fromUri("https://example.test/api/risk-characteristics"));
        Response created = resource.create(input, uriInfo);
        assertEquals(201, created.getStatus());
        assertSame(risk, created.getEntity());
        assertEquals(URI.create("https://example.test/api/risk-characteristics/7"), created.getLocation());
        assertOk(resource.update(7L, input), risk);
        verify(service).create("R1", "Sharp", "Cut", "Blade");
        verify(service).update(7L, "R1", "Sharp", "Cut", "Blade");
    }

    @Test
    void nullRiskBodiesAreRejectedBeforeDelegation() {
        assertEquals(400, assertThrows(BadRequestException.class, () -> resource.create(null, uriInfo)).getResponse().getStatus());
        assertEquals(400, assertThrows(BadRequestException.class, () -> resource.update(7L, null)).getResponse().getStatus());
        verifyNoInteractions(service, uriInfo);
    }

    @Test
    void mutationsDelegateAndReturnNoContent() {
        assertNoContent(resource.delete(7L));
        assertNoContent(resource.associateFamily(2L, 7L));
        assertNoContent(resource.disassociateFamily(2L, 7L));
        assertNoContent(resource.setOverride(3L, 7L, new OverrideInput("INCLUDE")));
        assertNoContent(resource.setOverride(3L, 7L, new OverrideInput("EXCLUDE")));
        assertNoContent(resource.removeOverride(3L, 7L));
        verify(service).delete(7L);
        verify(service).associateFamily(2L, 7L);
        verify(service).disassociateFamily(2L, 7L);
        verify(service).setOverride(3L, 7L, RiskCharacteristicOverrideAction.INCLUDE);
        verify(service).setOverride(3L, 7L, RiskCharacteristicOverrideAction.EXCLUDE);
        verify(service).removeOverride(3L, 7L);
    }

    @Test
    void invalidOverrideActionsAreRejectedBeforeDelegation() {
        for (OverrideInput invalid : java.util.Arrays.asList(null, new OverrideInput(null), new OverrideInput(""), new OverrideInput("include"), new OverrideInput("OTHER"))) {
            BadRequestException error = assertThrows(BadRequestException.class, () -> resource.setOverride(3L, 7L, invalid));
            assertEquals(400, error.getResponse().getStatus());
            assertEquals("Action must be INCLUDE or EXCLUDE", error.getMessage());
        }
        verifyNoInteractions(service);
    }

    private static void assertOk(Response response, Object entity) {
        assertEquals(200, response.getStatus());
        assertSame(entity, response.getEntity());
    }

    private static void assertNoContent(Response response) {
        assertEquals(204, response.getStatus());
        assertNull(response.getEntity());
    }
}
