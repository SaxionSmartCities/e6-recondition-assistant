package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.repository.DeviceDao;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class JobServiceSnapshotTest {
  private final JobService service = new JobService();
  private final DeviceService devices = mock(DeviceService.class);
  private final SecurityIdentity identity = mock(SecurityIdentity.class);
  private final DeviceType device = mock(DeviceType.class);
  private final Organization organization = mock(Organization.class);
  private final User user = mock(User.class);
  private final JobAuthorization authorization = mock(JobAuthorization.class);
  private final ConfigurationService configurations = mock(ConfigurationService.class);
  private final DeviceDao deviceDao = mock(DeviceDao.class);
  private final JobDao jobDao = mock(JobDao.class);
  private final JobAuditService audit = mock(JobAuditService.class);
  static WorkflowConfig configuration() {
    return new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection",
        "INSPECTION_POINT", true, 1, List.of(new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", null, null, null, null)))));
  }

  static ConfigurationPayload payload() {
    var payload = new ConfigurationPayload();
    payload.setId(5L);
    payload.setPayload("""
        {"workflowConfig":{"configurationVersionId":1,"schemaVersion":"1",
          "sections":[{"sectionKey":"inspection","displayName":"Inspection",
          "ruleType":"INSPECTION_POINT","rules":[{"ruleKey":"check","ruleType":"INSPECTION_POINT",
          "displayName":"Check","description":"","lockJobOnUnacceptableOutcome":false,"fixable":null,"correctiveAction":null,"photoRequired":null}]}]},
         "sourceConfigurations":[{"versionId":1,"versionNumber":1,"setId":2,"displayName":"Base","scope":"GLOBAL"}]}
        """);
    return payload;
  }

  @BeforeEach
  void setUp() throws Exception {
    setField("logger", mock(Logger.class));
    setField("deviceService", devices);
    setField("securityIdentity", identity);
    setField("authorization", authorization);
    org.mockito.Mockito.lenient().when(authorization.access(false)).thenReturn(user);
    org.mockito.Mockito.lenient().when(authorization.startOrganization(user, null)).thenReturn(organization);
    org.mockito.Mockito.lenient().when(user.getOrganization()).thenReturn(organization);
    org.mockito.Mockito.lenient().when(organization.getId()).thenReturn(4L);
    setField("devices", deviceDao);
    setField("jobs", jobDao);
    setField("audit", audit);
    setField("configurationService", configurations);
  }

  private void setField(String name, Object value) throws Exception {
    Field field = JobService.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(service, value);
  }

  @Test
  void serviceLoadsAndValidatesEffectiveSnapshotBeforeStarting() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(user.getId()).thenReturn(3L);
    var payload = payload();
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload);
    var registered = mock(Device.class);
    when(registered.getId()).thenReturn(7L);
    when(deviceDao.register(4L, "serial", 1L)).thenReturn(registered);
    assertEquals("inspection", service.startJob(1L, "serial", null).stepKey());
    var captured = org.mockito.ArgumentCaptor.forClass(Job.class);
    verify(jobDao).save(captured.capture());
    assertEquals(5L, captured.getValue().getConfigurationPayloadId());
  }

  @Test
  void invalidEffectiveSnapshotDoesNotStartJob() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    var payload = new ConfigurationPayload();
    payload.setId(5L);
    payload.setPayload("{\"versionNumber\":1,\"schemaVersion\":\"1\"}");
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload);
    assertEquals(422, assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.startJob(1L, "serial", null)).getResponse().getStatus());
    verifyNoInteractions(deviceDao, jobDao, audit);
  }

  @Test
  void rejectsMalformedWorkflowAndSourcesBeforeAnyPersistence() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    String valid = payload().getPayload();
    for (String invalid : List.of(
        "null", "{", "{}", "{\"versionNumber\":1,\"schemaVersion\":\"1\",\"configurationSections\":[]}",
        valid.replace("\"sourceConfigurations\":[{", "\"sourceConfigurations\":[null,{"),
        valid.replace("\"sourceConfigurations\":[{\"versionId\":1", "\"sourceConfigurations\":[{\"versionId\":0"),
        valid.replace("\"scope\":\"GLOBAL\"", "\"scope\":null"),
        valid.replace("\"scope\":\"GLOBAL\"", "\"scope\":0"),
        valid.replace("\"displayName\":\"Base\"", "\"displayName\":\"  \""),
        valid.replace("\"sourceConfigurations\":[{", "\"sourceConfigurations\":[{\"versionId\":1,\"versionNumber\":1,\"setId\":2,\"displayName\":\"Base\",\"scope\":\"GLOBAL\"},{"),
        valid.replace("\"ruleKey\":\"check\"", "\"ruleKey\":\"\""),
        valid.replace("\"photoRequired\":null", "\"photoRequired\":\"INVALID\""),
        valid.replace("\"fixable\":null", "\"fixable\":\"true\""),
        valid.replace("\"lockJobOnUnacceptableOutcome\":false", "\"metadata\":{}"),
        valid.replace("\"versionNumber\":1", "\"versionNumber\":\"1\""),
        valid + " {}")) {
      var payload = payload();
      payload.setPayload(invalid);
      when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload);
      assertEquals(422, assertThrows(jakarta.ws.rs.ClientErrorException.class,
          () -> service.startJob(1L, "serial", null), invalid).getResponse().getStatus());
    }
    verifyNoInteractions(deviceDao, jobDao, audit);
  }

  @Test
  void startsWithPinnedSnapshotAndPersistsInitialAction() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(user.getId()).thenReturn(3L);
    var registered = mock(Device.class);
    when(registered.getId()).thenReturn(7L);
    when(deviceDao.register(4L, "serial", 1L)).thenReturn(registered);
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload());
    var action = service.startJob(1L, "serial", null);
    var captured = org.mockito.ArgumentCaptor.forClass(Job.class);
    verify(jobDao).save(captured.capture());
    var job = captured.getValue();
    assertEquals(5L, job.getConfigurationPayloadId());
    assertEquals(4L, job.getOrganizationId());
    assertEquals(7L, job.getDeviceId());
    assertEquals(3L, job.getOperatorId());
    assertEquals(job.getId().toString(), action.jobId());
    assertEquals("inspection", action.stepKey());
    assertEquals("IN_PROGRESS", job.getStatus());
    assertEquals(1L, job.getActionRevision());
    verify(audit).appendHuman(eq(job), eq(user), eq("JOB_STARTED"), any());
    var order = org.mockito.Mockito.inOrder(deviceDao, jobDao, audit);
    order.verify(deviceDao).register(4L, "serial", 1L);
    order.verify(jobDao).save(job);
    order.verify(audit).appendHuman(eq(job), eq(user), eq("JOB_STARTED"), any());
  }

  @Test
  void selectedOrganizationIsUsedForSnapshotAndPersistedJob() throws Exception {
    var target = mock(Organization.class);
    when(authorization.startOrganization(user, 9L)).thenReturn(target);
    when(target.getId()).thenReturn(9L);
    when(user.getId()).thenReturn(3L);
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    var registered = mock(Device.class);
    when(registered.getId()).thenReturn(7L);
    when(deviceDao.register(9L, "serial", 1L)).thenReturn(registered);
    when(configurations.getEffectiveConfigurationPayload(device, target)).thenReturn(payload());
    service.startJob(1L, "serial", 9L);
    verify(configurations).getEffectiveConfigurationPayload(device, target);
    var captured = org.mockito.ArgumentCaptor.forClass(Job.class);
    verify(jobDao).save(captured.capture());
    assertEquals(9L, captured.getValue().getOrganizationId());
  }

  @Test
  void missingSnapshotIdPreventsWorkflowStart() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    var payload = payload();
    payload.setId(0L);
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload);
    assertThrows(jakarta.ws.rs.BadRequestException.class,
        () -> service.startJob(1L, "serial", null));
    verifyNoInteractions(deviceDao, jobDao, audit);
  }

  @Test
  void missingDevicePreventsSnapshotAndWorkflowStart() {
    when(devices.findDeviceType(1L)).thenReturn(Optional.empty());
    assertThrows(NotFoundException.class, () -> service.startJob(1L, "serial", null));
    verifyNoInteractions(configurations);
  }

  @Test
  void invalidConfigurationPreventsPersistence() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    var payload = payload();
    payload.setPayload("{}");
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload);
    assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> service.startJob(1L, "serial", null));
    verifyNoInteractions(deviceDao, jobDao, audit);
  }

  @Test
  void deviceRegistrationFailurePreventsJobAndAudit() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(deviceDao.register(4L, "serial", 1L)).thenThrow(new IllegalArgumentException("wrong type"));
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload());
    assertThrows(IllegalArgumentException.class, () -> service.startJob(1L, "serial", null));
    verifyNoInteractions(jobDao, audit);
  }

  @Test
  void jobPersistenceFailurePreventsAudit() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(user.getId()).thenReturn(3L);
    var registered = mock(Device.class);
    when(registered.getId()).thenReturn(7L);
    when(deviceDao.register(4L, "serial", 1L)).thenReturn(registered);
    when(jobDao.save(any())).thenThrow(new IllegalStateException("database unavailable"));
    when(configurations.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload());
    assertThrows(IllegalStateException.class, () -> service.startJob(1L, "serial", null));
    verifyNoInteractions(audit);
  }

}