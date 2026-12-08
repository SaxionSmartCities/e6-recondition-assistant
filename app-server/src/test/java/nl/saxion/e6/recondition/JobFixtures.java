package nl.saxion.e6.recondition;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.time.OffsetDateTime;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;

public final class JobFixtures {
  private JobFixtures() {}

  public static User user(long id) {
    var user = new User();
    user.setId(id);
    return user;
  }

  public static Job job(long id, long orgId, long deviceId, long operatorId,
      long payloadId, String status, OffsetDateTime createdAt) {
    var org = new Organization();
    org.setId(orgId);
    var device = mock(Device.class);
    lenient().when(device.getId()).thenReturn(deviceId);
    var payload = new ConfigurationPayload();
    payload.setId(payloadId);
    return new Job(id, org, device, user(operatorId), payload, JobStatus.valueOf(status), createdAt);
  }
}