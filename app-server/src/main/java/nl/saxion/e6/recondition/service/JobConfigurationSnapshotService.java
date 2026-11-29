package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;

@ApplicationScoped
public class JobConfigurationSnapshotService {
  @Inject private ConfigurationService configurationService;

  @Transactional(value = Transactional.TxType.REQUIRES_NEW, rollbackOn = BusinessException.class)
  public Long pin(DeviceType deviceType, Organization organization) throws NotFoundException {
    return configurationService.getEffectiveConfigurationPayload(deviceType, organization).getId();
  }
}