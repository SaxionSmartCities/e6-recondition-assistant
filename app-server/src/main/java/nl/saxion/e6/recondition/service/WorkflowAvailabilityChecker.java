package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.OrganizationDao;

@ApplicationScoped
public class WorkflowAvailabilityChecker {
  @Inject DeviceService devices;
  @Inject WorkflowSnapshotResolver resolver;
  @Inject OrganizationDao organizations;

  @Transactional(Transactional.TxType.REQUIRES_NEW)
  public boolean available(Long deviceTypeId, Long organizationId) throws NotFoundException {
    var type = devices.findDeviceType(deviceTypeId);
    if (type.isEmpty()) return false;
    var organization = organizations.find(organizationId)
        .orElseThrow(() -> new IllegalStateException("Organization no longer exists"));
    var snapshot = resolver.resolve(type.get(), organization);
    WorkflowEvidenceFreeValidator.requireEvidenceFree(snapshot);
    new WorkflowRehydration(snapshot).start();
    return true;
  }
}