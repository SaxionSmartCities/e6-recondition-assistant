package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.ws.rs.BadRequestException;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import org.junit.jupiter.api.Test;

class JobPathIdBoundsTest {
  @Test
  void allJobEndpointsRejectOutOfRangeIdsAndAcceptBoundaries() throws Exception {
    var resources = List.of(new WorkflowJobsResource(), new WorkflowEvidenceAssociationsResource(),
        new StagedWorkflowEvidenceResource(), new JobEvidenceResource(), new JobAuditResource());
    int endpoints = 0;
    for (var resource : resources) {
      for (var method : resource.getClass().getDeclaredMethods()) {
        var types = method.getParameterTypes();
        if (!java.lang.reflect.Modifier.isPublic(method.getModifiers()) || types.length == 0
            || types[0] != Long.class || method.getName().equals("getWorkflowAvailability")) continue;
        endpoints++;
        for (Long id : new Long[] {null, -1L, 0L, 9007199254740992L, Long.MAX_VALUE}) {
          var args = new Object[types.length];
          args[0] = id;
          var error = assertThrows(InvocationTargetException.class, () -> method.invoke(resource, args));
          assertInstanceOf(BadRequestException.class, error.getCause(), method.getName());
          assertEquals("Job ID must be between 1 and 9007199254740991", error.getCause().getMessage(), method.getName());
        }
        for (long id : new long[] {1L, 9007199254740991L}) {
          var args = new Object[types.length];
          args[0] = id;
          try {
            method.invoke(resource, args);
          } catch (InvocationTargetException error) {
            assertNotEquals("Job ID must be between 1 and 9007199254740991", error.getCause().getMessage(), method.getName());
          }
        }
      }
    }
    assertEquals(17, endpoints);
  }
}
