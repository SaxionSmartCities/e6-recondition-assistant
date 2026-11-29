package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.Device;

@ApplicationScoped
public class DeviceDao {
  @Inject private EntityManager em;

  public Device save(Device device) {
    em.persist(device);
    return device;
  }

  public Device register(long organizationId, String identifier, long deviceTypeId) {
    em.createNativeQuery("insert into device (organization_id, identifier, device_type_id) values (:org, :identifier, :type) on conflict (organization_id, identifier) do nothing")
        .setParameter("org", organizationId).setParameter("identifier", identifier)
        .setParameter("type", deviceTypeId).executeUpdate();
    Device device = find(organizationId, identifier).orElseThrow();
    if (device.getDeviceTypeId() != deviceTypeId) {
      throw new IllegalArgumentException("Device identifier already belongs to a different device type");
    }
    return device;
  }

  public Optional<Device> find(long organizationId, String identifier) {
    return em.createQuery("select d from Device d where d.organizationId = :org and d.identifier = :identifier", Device.class)
        .setParameter("org", organizationId).setParameter("identifier", identifier)
        .getResultStream().findFirst();
  }
}