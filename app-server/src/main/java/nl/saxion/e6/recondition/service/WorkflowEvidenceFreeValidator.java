package nl.saxion.e6.recondition.service;

import java.util.List;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;

/** Fail-closed evidence eligibility for the initial workflow slice. */
final class WorkflowEvidenceFreeValidator {
  private WorkflowEvidenceFreeValidator() {}

  static void requireEvidenceFree(
      ConfigurationVersion global, ConfigurationVersion organization, List<ConfigurationSection> sections) {
    if (global != null) {
      requireDisabled(global.getIntakePhotoRequired());
      requireDisabled(global.getFinalPhotoRequired());
    }
    if (organization != null) {
      requireDisabled(organization.getIntakePhotoRequired());
      requireDisabled(organization.getFinalPhotoRequired());
    }
    for (var section : sections) {
      for (var link : section.getRules()) {
        if (link.getRule().getPhotoRequired() != PhotoRequiredType.NO) {
          throw new IllegalArgumentException("Required or unknown defect evidence is unsupported");
        }
      }
    }
  }

  private static void requireDisabled(Boolean required) {
    if (!Boolean.FALSE.equals(required)) {
      throw new IllegalArgumentException("Required or unknown workflow evidence is unsupported");
    }
  }
}