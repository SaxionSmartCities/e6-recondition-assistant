package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.workflow.Functions;
import jakarta.transaction.Transactional;
import java.lang.reflect.Field;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.DeviceFamily;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.CreateException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflowInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.slf4j.Logger;

class JobServiceSnapshotTest {
  private final JobService service = new JobService();
  private final DeviceService devices = mock(DeviceService.class);
  private final SecurityIdentity identity = mock(SecurityIdentity.class);
  private final JobConfigurationSnapshotService snapshots = mock(JobConfigurationSnapshotService.class);
  private final WorkflowClient client = mock(WorkflowClient.class);
  private final DeviceType device = mock(DeviceType.class);
  private final Organization organization = mock(Organization.class);
  private final User user = mock(User.class);
  private final JobAuthorization authorization = mock(JobAuthorization.class);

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
    setField("snapshotService", snapshots);
    setField("workflowClient", client);
    setField("temporalTaskQueue", "test");
  }

  private void setField(String name, Object value) throws Exception {
    Field field = JobService.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(service, value);
  }

  @Test
  void startsOnlyAfterPinReturnsAndPassesSnapshotId() throws Exception {
    var family = mock(DeviceFamily.class);
    var workflow = mock(ReconditionerWorkflow.class);
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(device.getDeviceFamily()).thenReturn(family);
    when(family.getId()).thenReturn(2L);
    when(identity.getRealUser()).thenReturn(user);
    when(user.getId()).thenReturn(3L);
    when(user.getOrganization()).thenReturn(organization);
    when(organization.getId()).thenReturn(4L);
    when(snapshots.pin(device, organization)).thenReturn(5L);
    when(client.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class)))
        .thenReturn(workflow);
    var action = mock(nl.saxion.e6.reconditioner.workflow.StepAction.class);
    when(workflow.getCurrentAction()).thenReturn(action);
    try (MockedStatic<WorkflowClient> temporal = mockStatic(WorkflowClient.class)) {
      temporal.when(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)))
          .thenAnswer(invocation -> {
            verify(snapshots).pin(device, organization);
            ReconditionerWorkflowInput input = invocation.getArgument(1);
            assertEquals(5L, input.configurationPayloadId());
            assertEquals(1L, input.deviceTypeId());
            assertEquals(4L, input.organizationId());
            return null;
          });
      assertEquals(action, service.startJob(1L, "serial"));
      temporal.verify(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)));
    }
  }

  @Test
  void selectedOrganizationIsUsedForSnapshotAndTemporalMetadata() throws Exception {
    var target = mock(Organization.class);
    var family = mock(DeviceFamily.class);
    var workflow = mock(ReconditionerWorkflow.class);
    when(authorization.startOrganization(user, 9L)).thenReturn(target);
    when(target.getId()).thenReturn(9L);
    when(user.getId()).thenReturn(3L);
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(device.getDeviceFamily()).thenReturn(family);
    when(family.getId()).thenReturn(2L);
    when(snapshots.pin(device, target)).thenReturn(5L);
    when(client.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class)))
        .thenAnswer(invocation -> {
          WorkflowOptions options = invocation.getArgument(1);
          assertEquals(9L, options.getTypedSearchAttributes().get(nl.saxion.e6.reconditioner.workflow.JobSearchAttributes.ORGANIZATION_ID));
          return workflow;
        });
    when(workflow.getCurrentAction()).thenReturn(mock(nl.saxion.e6.reconditioner.workflow.StepAction.class));
    try (MockedStatic<WorkflowClient> temporal = mockStatic(WorkflowClient.class)) {
      temporal.when(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)))
          .thenAnswer(invocation -> {
            ReconditionerWorkflowInput input = invocation.getArgument(1);
            assertEquals(9L, input.organizationId());
            return null;
          });
      service.startJob(1L, "serial", 9L);
      verify(snapshots).pin(device, target);
    }
  }

  @Test
  void snapshotFailurePreventsWorkflowStart() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(identity.getRealUser()).thenReturn(user);
    when(user.getOrganization()).thenReturn(organization);
    when(snapshots.pin(device, organization)).thenThrow(new NotFoundException("no configuration"));
    assertThrows(NotFoundException.class, () -> service.startJob(1L, "serial"));
    verifyNoInteractions(client);
  }

  @Test
  void missingSnapshotIdPreventsWorkflowStart() throws Exception {
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(identity.getRealUser()).thenReturn(user);
    when(user.getOrganization()).thenReturn(organization);
    assertThrows(CreateException.class, () -> service.startJob(1L, "serial"));
    verifyNoInteractions(client);
  }

  @Test
  void missingDevicePreventsSnapshotAndWorkflowStart() {
    when(devices.findDeviceType(1L)).thenReturn(Optional.empty());
    assertThrows(NotFoundException.class, () -> service.startJob(1L, "serial"));
    verifyNoInteractions(snapshots, client);
  }

  @Test
  void uncertainStartIncludesAllocatedJobId() throws Exception {
    var family = mock(DeviceFamily.class);
    var workflow = mock(ReconditionerWorkflow.class);
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(device.getDeviceFamily()).thenReturn(family);
    when(family.getId()).thenReturn(2L);
    when(identity.getRealUser()).thenReturn(user);
    when(user.getId()).thenReturn(3L);
    when(snapshots.pin(device, organization)).thenReturn(5L);
    when(client.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
    try (MockedStatic<WorkflowClient> temporal = mockStatic(WorkflowClient.class)) {
      temporal.when(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)))
          .thenThrow(new RuntimeException("connection lost"));
      var error = assertThrows(JobStartupException.class, () -> service.startJob(1L, "serial"));
      org.junit.jupiter.api.Assertions.assertTrue(error.isUncertain());
      org.junit.jupiter.api.Assertions.assertTrue(error.getJobId().startsWith("job-"));
    }
  }

  @Test
  void initializationFailurePreservesConfigurationType() throws Exception {
    var family = mock(DeviceFamily.class);
    var workflow = mock(ReconditionerWorkflow.class);
    var untyped = mock(io.temporal.client.WorkflowStub.class);
    var failure = mock(io.temporal.client.WorkflowFailedException.class);
    when(failure.getCause()).thenReturn(io.temporal.failure.ApplicationFailure.newNonRetryableFailure(
        "unsupported configuration", "InvalidConfiguration"));
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(device.getDeviceFamily()).thenReturn(family);
    when(family.getId()).thenReturn(2L);
    when(identity.getRealUser()).thenReturn(user);
    when(user.getId()).thenReturn(3L);
    when(snapshots.pin(device, organization)).thenReturn(5L);
    when(client.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
    when(untyped.getResult(100, java.util.concurrent.TimeUnit.MILLISECONDS, Object.class)).thenThrow(failure);
    try (MockedStatic<WorkflowClient> temporal = mockStatic(WorkflowClient.class);
         MockedStatic<io.temporal.client.WorkflowStub> stubs = mockStatic(io.temporal.client.WorkflowStub.class)) {
      temporal.when(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)))
          .thenReturn(null);
      stubs.when(() -> io.temporal.client.WorkflowStub.fromTyped(workflow)).thenReturn(untyped);
      var error = assertThrows(JobStartupException.class, () -> service.startJob(1L, "serial"));
      assertEquals("InvalidConfiguration", error.getCode());
      org.junit.jupiter.api.Assertions.assertFalse(error.isUncertain());
    }
  }

  @Test
  void startupDeadlineReturnsUncertainJobId() throws Exception {
    var family = mock(DeviceFamily.class);
    var workflow = mock(ReconditionerWorkflow.class);
    when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(device.getDeviceFamily()).thenReturn(family);
    when(family.getId()).thenReturn(2L);
    when(identity.getRealUser()).thenReturn(user);
    when(user.getId()).thenReturn(3L);
    when(snapshots.pin(device, organization)).thenReturn(5L);
    when(client.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
    try (MockedStatic<WorkflowClient> temporal = mockStatic(WorkflowClient.class)) {
      temporal.when(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)))
          .thenAnswer(invocation -> {
            while (!io.grpc.Context.current().isCancelled()) Thread.sleep(10);
            throw new RuntimeException("deadline exceeded");
          });
      long start = System.nanoTime();
      var error = assertThrows(JobStartupException.class, () -> service.startJob(1L, "serial"));
      org.junit.jupiter.api.Assertions.assertTrue(error.isUncertain());
      org.junit.jupiter.api.Assertions.assertTrue(error.getJobId().startsWith("job-"));
      org.junit.jupiter.api.Assertions.assertTrue(java.util.concurrent.TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start) < 8);
    }
  }

  @Test
  void pinDelegatesToEffectiveConfiguration() throws Exception {
    var config = mock(ConfigurationService.class);
    var payload = mock(ConfigurationPayload.class);
    var pinning = new JobConfigurationSnapshotService();
    Field field = JobConfigurationSnapshotService.class.getDeclaredField("configurationService");
    field.setAccessible(true);
    field.set(pinning, config);
    when(config.getEffectiveConfigurationPayload(device, organization)).thenReturn(payload);
    when(payload.getId()).thenReturn(5L);
    assertEquals(5L, pinning.pin(device, organization));
  }

  @Test
  void snapshotBoundaryRequiresNewTransaction() throws Exception {
    Transactional annotation = JobConfigurationSnapshotService.class
        .getMethod("pin", DeviceType.class, Organization.class).getAnnotation(Transactional.class);
    assertEquals(Transactional.TxType.REQUIRES_NEW, annotation.value());
  }
}