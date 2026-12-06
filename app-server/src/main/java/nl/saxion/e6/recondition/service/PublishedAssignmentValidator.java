package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;

@ApplicationScoped
public class PublishedAssignmentValidator {
  @Inject ConfigurationVersionDao versions;
  @Inject DeviceTypeDao types;

  public void validateReplacement(ConfigurationVersion candidate) {
    throw unavailable();
  }

  public void validateFamilyChange(DeviceType type, DeviceFamily newFamily) {
    throw unavailable();
  }

  public void validateOverrideRemoval(ConfigurationSet override) {
    throw unavailable();
  }

  static boolean applies(ConfigurationVersion version, DeviceType type) {
    throw unavailable();
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("Published assignment validation is temporarily unavailable");
  }
}
