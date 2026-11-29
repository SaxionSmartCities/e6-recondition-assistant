package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.List;
import nl.saxion.e6.recondition.service.JobAuditService;
import org.junit.jupiter.api.Test;

class JobAuditResourceTest {
  @Test
  void delegatesAuditOperations() throws Exception {
    var resource = new JobAuditResource();
    var service = mock(JobAuditService.class);
    Field field = JobAuditResource.class.getDeclaredField("audit");
    field.setAccessible(true);
    field.set(resource, service);
    var events = List.of(new JobAuditService.Event("job", "id", 1L, "type", "detail", "issuer", "subject", "time"));
    when(service.list("job")).thenReturn(events);
    assertSame(events, resource.listJobAuditEvents("job").getEntity());
  }
}