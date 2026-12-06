package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import nl.saxion.e6.recondition.domain.ApplicabilityModeType;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;

/**
 * Validates hypothetical assignments without changing persisted state. The caller must acquire the
 * publication gate before entity locks, invoke this before changing assignments, and hold the gate
 * until transaction completion. Inputs must identify persisted types, families and sets; replacement
 * assumes the set's target and layer are unchanged.
 */
@ApplicationScoped
public class PublishedAssignmentValidator {
  @Inject ConfigurationVersionDao versions;
  @Inject DeviceTypeDao types;

  /** Replace the published version of the candidate's persisted set with the candidate. */
  public void validateReplacement(ConfigurationVersion candidate) {
    Objects.requireNonNull(candidate, "candidate");
    var set = Objects.requireNonNull(candidate.getConfigurationSet(), "configurationSet");
    requireId(set.getId(), "configuration set");
    var affected = set.getDeviceType() == null
        ? types.findByFamily(Objects.requireNonNull(set.getDeviceFamily(), "deviceFamily"))
        : List.of(set.getDeviceType());
    for (var type : affected) {
      validate(type, type.getDeviceFamily(), set, candidate, layer(set));
    }
  }

  /** Evaluate all layers as if the persisted type belonged to the supplied family. */
  public void validateFamilyChange(DeviceType type, DeviceFamily newFamily) {
    validate(Objects.requireNonNull(type, "type"), Objects.requireNonNull(newFamily, "newFamily"),
        null, null, null);
  }

  /** Evaluate the layer after removing the published version of a type-specific set. */
  public void validateOverrideRemoval(ConfigurationSet override) {
    Objects.requireNonNull(override, "override");
    requireId(override.getId(), "configuration set");
    var type = Objects.requireNonNull(override.getDeviceType(), "override deviceType");
    validate(type, type.getDeviceFamily(), override, null, layer(override));
  }

  private void validate(DeviceType type, DeviceFamily family, ConfigurationSet replaced,
      ConfigurationVersion candidate, Layer affectedLayer) {
    requireId(type.getId(), "device type");
    Objects.requireNonNull(family, "deviceFamily");
    requireId(family.getId(), "device family");
    var prospective = new ArrayList<>(versions.publishedForAssignment(type, family));
    if (replaced != null) {
      prospective.removeIf(v -> Objects.equals(v.getConfigurationSet().getId(), replaced.getId()));
    }
    if (candidate != null) {
      prospective.add(candidate);
    }
    Map<Layer, List<ConfigurationVersion>> layers = new HashMap<>();
    for (var version : prospective) {
      var set = version.getConfigurationSet();
      var layer = layer(set);
      if (affectedLayer == null || affectedLayer.equals(layer)) {
        layers.computeIfAbsent(layer, ignored -> new ArrayList<>()).add(version);
      }
    }
    for (var entry : layers.entrySet()) {
      if (entry.getValue().stream().anyMatch(v -> v.getConfigurationSet().getDeviceType() != null
          && Objects.equals(v.getConfigurationSet().getDeviceType().getId(), type.getId()))) {
        continue;
      }
      var conflicts = new TreeSet<Long>();
      for (var version : entry.getValue()) {
        var set = version.getConfigurationSet();
        if (set.getDeviceType() == null && set.getDeviceFamily() != null
            && Objects.equals(set.getDeviceFamily().getId(), family.getId())
            && applies(version, type)) {
          conflicts.add(requireId(set.getId(), "configuration set"));
        }
      }
      if (conflicts.size() > 1) {
        throw new IllegalStateException("Ambiguous published family assignments for device type "
            + type.getId() + " (" + type.getDisplayName() + "), layer " + entry.getKey().scope()
            + ", organization " + entry.getKey().organizationId() + ": sets " + conflicts);
      }
    }
  }

  static boolean applies(ConfigurationVersion version, DeviceType type) {
    boolean listed = version.getApplicabilityDeviceTypes().stream()
        .anyMatch(t -> Objects.equals(t.getId(), type.getId()));
    return version.getApplicabilityMode() == ApplicabilityModeType.ONLY_INCLUDED ? listed : !listed;
  }

  private Layer layer(ConfigurationSet set) {
    return new Layer(Objects.requireNonNull(set.getScopeType(), "scopeType"),
        set.getOrganization() == null ? null : requireId(set.getOrganization().getId(), "organization"));
  }

  private Long requireId(Long id, String name) {
    return Objects.requireNonNull(id, name + " must be persisted");
  }

  private record Layer(ConfigSetScopeType scope, Long organizationId) {}
}