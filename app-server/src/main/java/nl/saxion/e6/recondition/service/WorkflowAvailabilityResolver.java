package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.exceptions.NotFoundException;

@ApplicationScoped
public class WorkflowAvailabilityResolver {
  @Inject DeviceService devices;
  @Inject WorkflowSnapshotResolver resolver;
  @Inject EntityManager em;

  @Transactional(Transactional.TxType.REQUIRES_NEW)
  public boolean available(Long deviceTypeId, Long organizationId) throws NotFoundException {
    var type = devices.findDeviceType(deviceTypeId);
    if (type.isEmpty()) return false;
    var organization = em.find(Organization.class, organizationId);
    if (organization == null) throw new IllegalStateException("Organization no longer exists");
    new WorkflowRehydration(resolver.resolve(type.get(), organization)).start();
    return true;
  }
}