package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;

/** Reviews the prospective organization-local workflow under the publication gate. */
@ApplicationScoped
public class PublicationImpactService {
  @Inject ConfigurationVersionDao versions;
  @Inject DeviceTypeDao types;
  @Inject ConfigurationAuthorization authorization;
  @Inject WorkflowSnapshotResolver resolver;

  public enum Layer { FAMILY, TYPE }

  public record Assignment(Long setId, Long versionId, List<Long> conflictingSetIds) {
    public Assignment { conflictingSetIds = List.copyOf(conflictingSetIds); }
    boolean present() { return setId != null || !conflictingSetIds.isEmpty(); }
  }
  public record LayerChange(Long typeId, Layer layer, Long organizationId,
      Assignment before, Assignment after, boolean lost) {}
  public record Context(Long typeId, Long organizationId) {}
  public record Availability(Long typeId, Long organizationId, boolean available) {}
  public record Conflict(Long typeId, Layer layer, Long organizationId,
      List<Long> setIds) {
    public Conflict { setIds = List.copyOf(setIds); }
  }
  public record Report(Long candidateId, int candidateRevision, List<LayerChange> changes,
      List<Context> newlyUnavailable, List<Conflict> conflicts, List<Availability> availability,
      List<String> reviewedState) {
    public Report {
      changes = List.copyOf(changes);
      newlyUnavailable = List.copyOf(newlyUnavailable);
      conflicts = List.copyOf(conflicts);
      availability = List.copyOf(availability);
      reviewedState = List.copyOf(reviewedState);
    }

    /** Fingerprints the ordered report using a versioned, length-delimited binary encoding. */
    public String fingerprint() {
      try {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeUTF("publication-impact-v2");
        writeLong(out, candidateId);
        out.writeInt(candidateRevision);
        out.writeInt(changes.size());
        for (var change : changes) {
          writeLong(out, change.typeId());
          out.writeUTF(change.layer().name());
          writeLong(out, change.organizationId());
          writeAssignment(out, change.before());
          writeAssignment(out, change.after());
          out.writeBoolean(change.lost());
        }
        out.writeInt(newlyUnavailable.size());
        for (var context : newlyUnavailable) {
          writeLong(out, context.typeId());
          writeLong(out, context.organizationId());
        }
        out.writeInt(conflicts.size());
        for (var conflict : conflicts) {
          writeLong(out, conflict.typeId());
          out.writeUTF(conflict.layer().name());
          writeLong(out, conflict.organizationId());
          writeIds(out, conflict.setIds());
        }
        out.writeInt(availability.size());
        for (var item : availability) {
          writeLong(out, item.typeId());
          writeLong(out, item.organizationId());
          out.writeBoolean(item.available());
        }
        out.writeInt(reviewedState.size());
        for (var item : reviewedState) out.writeUTF(item);
        var digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes.toByteArray()));
      } catch (IOException | NoSuchAlgorithmException ex) {
        throw new IllegalStateException("Cannot fingerprint publication impact", ex);
      }
    }

    private static void writeLong(DataOutputStream out, Long value) throws IOException {
      out.writeBoolean(value != null);
      if (value != null) out.writeLong(value);
    }

    private static void writeIds(DataOutputStream out, List<Long> ids) throws IOException {
      out.writeInt(ids.size());
      for (var id : ids) writeLong(out, id);
    }

    private static void writeAssignment(DataOutputStream out, Assignment assignment) throws IOException {
      writeLong(out, assignment.setId());
      writeLong(out, assignment.versionId());
      writeIds(out, assignment.conflictingSetIds());
    }
  }

  /** Locks the publication gate for a consistent comparison; no assignment is modified. */
  @Transactional
  public Report calculate(Long candidateId) {
    if (candidateId == null || candidateId <= 0) throw new BadRequestException("Invalid candidate");
    versions.lockPublicationGate();
    var candidate = versions.find(candidateId).orElseThrow(() -> new NotFoundException("Version not found"));
    var set = candidate.getConfigurationSet();
    Long ownerId = set.getOrganization() == null ? null : set.getOrganization().getId();
    authorization.authorize(set.getScopeType(), ownerId);
    if (candidate.getStatus() != ConfigVersionStateType.DRAFT
        || (set.getScopeType() != ConfigSetScopeType.GLOBAL
            && set.getScopeType() != ConfigSetScopeType.ORGANIZATION)) {
      throw new BadRequestException("Candidate must be a global or organization draft");
    }
    var changes = new ArrayList<LayerChange>();
    var unavailable = new ArrayList<Context>();
    var conflicts = new ArrayList<Conflict>();
    var availability = new ArrayList<Availability>();
    var reviewedState = new ArrayList<String>();
    versions.publishedBySet(set.getId()).stream().sorted(java.util.Comparator.comparing(ConfigurationVersion::getId))
        .forEach(v -> reviewedState.add("set:" + v.getId() + ":" + v.getVersion()));
    if (set.getScopeType() == ConfigSetScopeType.GLOBAL) {
      return new Report(candidate.getId(), candidate.getVersion(), changes, unavailable, conflicts, availability, reviewedState);
    }
    var affected = set.getDeviceType() == null ? types.findByFamily(set.getDeviceFamily())
        : List.of(set.getDeviceType());
    var org = set.getOrganization();
    for (var type : affected.stream().sorted(java.util.Comparator.comparing(DeviceType::getId)).toList()) {
      var before = versions.publishedForOrganization(type, org);
      before.stream().sorted(java.util.Comparator.comparing(ConfigurationVersion::getId))
          .forEach(v -> reviewedState.add(type.getId() + ":" + v.getId() + ":" + v.getVersion()));
      var after = new ArrayList<>(before);
      after.removeIf(v -> Objects.equals(v.getConfigurationSet().getId(), set.getId()));
      after.add(candidate);
      var oldSelection = WorkflowSnapshotResolver.select(before);
      var selection = WorkflowSnapshotResolver.select(after);
      var oldEffective = WorkflowSnapshotResolver.effectiveSelection(oldSelection);
      var effective = WorkflowSnapshotResolver.effectiveSelection(selection);
      record(type, Layer.FAMILY, org.getId(), assignment(oldEffective.families()), assignment(effective.families()), changes, conflicts);
      record(type, Layer.TYPE, org.getId(), assignment(oldEffective.types()), assignment(effective.types()), changes, conflicts);
      boolean available = false;
      if (selection.families().size() <= 1 && selection.types().size() <= 1) {
        try {
          new WorkflowRehydration(resolver.resolveSelection(selection)).start();
          available = true;
        } catch (nl.saxion.e6.recondition.exceptions.NotFoundException | IllegalArgumentException ex) {
          // A missing or invalid workflow is an expected publication gap.
        }
      }
      availability.add(new Availability(type.getId(), org.getId(), available));
      if (!available) unavailable.add(new Context(type.getId(), org.getId()));
    }
    return new Report(candidate.getId(), candidate.getVersion(), changes, unavailable, conflicts, availability, reviewedState);
  }

  private static void record(DeviceType type, Layer scope, Long orgId,
      Assignment before, Assignment after, List<LayerChange> changes, List<Conflict> conflicts) {
    if (!before.equals(after)) {
      changes.add(new LayerChange(type.getId(), scope, orgId, before, after, before.present() && !after.present()));
    }
    if (!after.conflictingSetIds().isEmpty()) {
      conflicts.add(new Conflict(type.getId(), scope, orgId, after.conflictingSetIds()));
    }
  }

  private static Assignment assignment(List<ConfigurationVersion> selected) {
    var ids = new TreeSet<Long>();
    selected.forEach(v -> ids.add(v.getConfigurationSet().getId()));
    if (ids.size() > 1) return new Assignment(null, null, List.copyOf(ids));
    if (selected.isEmpty()) return new Assignment(null, null, List.of());
    var version = selected.getFirst();
    return new Assignment(version.getConfigurationSet().getId(), version.getId(), List.of());
  }
}