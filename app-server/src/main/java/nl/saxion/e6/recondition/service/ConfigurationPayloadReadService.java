package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.JobDao;

@ApplicationScoped
public class ConfigurationPayloadReadService {
  @Inject JobAuthorization authorization;
  @Inject JobDao jobs;
  @Inject ConfigurationPayloadDao configurationPayloadDao;

  @Transactional
  public ConfigurationPayload read(Long id) throws NotFoundException {
    var user = authorization.access(false);
    if (!authorization.hasVerifiedRole(user, "administrator")
        && (id == null || !jobs.hasPayloadInOrganization(id, user.getOrganization().getId()))) {
      throw new NotFoundException("Configuration payload not found");
    }
    if (id == null) throw new NotFoundException("Configuration payload not found");
    return configurationPayloadDao
            .find(id)
            .orElseThrow(() -> new NotFoundException("Configuration payload not found: " + id));
  }
}