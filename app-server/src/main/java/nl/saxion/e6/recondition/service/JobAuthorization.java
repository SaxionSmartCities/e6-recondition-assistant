package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;

@RequestScoped
public class JobAuthorization {
  @Inject SecurityIdentity identity;
  @Inject KeycloakJwtUserMapper tokenMapper;
  @Inject UserDao users;
  @Inject private nl.saxion.e6.recondition.repository.JobDao jobs;

  User access(boolean technician) {
    if (identity.isAnonymous() || identity.isWorker() || identity.getToken() == null || identity.getRealUser() == null) {
      throw new ForbiddenException("Authenticated active user required");
    }
    var token = tokenMapper.mapToUser(identity.getToken());
    if (token == null || token.getOrganization() == null || token.getRoles() == null)
      throw new ForbiddenException("Current organization and role required");
    User user = users.findByIssuerSubject(User.USER_ORGANIZATION, token.getIssuer(), token.getSubject())
        .orElseThrow(() -> new ForbiddenException("User not found"));
    if (user.getId() == null || !Objects.equals(user.getId(), identity.getRealUser().getId())
        || user.getStatus() != UserStatusType.ACTIVE || user.getRoles() == null
        || user.getOrganization() == null || user.getOrganization().getId() == null
        || user.getOrganization().getStatus() != OrgStatusType.ACTIVE
        || token.getOrganization().getManagedId() == null
        || !Objects.equals(user.getOrganization().getManagedId(), token.getOrganization().getManagedId())
        || !(hasVerifiedRole(user, "administrator") || hasVerifiedRole(user, "supervisor")
            || hasVerifiedRole(user, "technician") || (!technician && hasVerifiedRole(user, "operator")))) {
      throw new ForbiddenException("Insufficient job permissions");
    }
    return user;
  }

  User authorizeJob(String jobId, boolean technician) {
    User user = access(technician);
    var job = job(jobId, false);
    authorizeOwner(user, job);
    return user;
  }

  nl.saxion.e6.recondition.domain.entity.Job job(String jobId, boolean lock) {
    long id;
    try {
      id = Long.parseLong(jobId);
      if (id <= 0 || id > 9007199254740991L || !Long.toString(id).equals(jobId)) throw new IllegalArgumentException();
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new jakarta.ws.rs.NotFoundException("Job not found");
    }
    return (lock ? jobs.lock(id) : jobs.find(id))
        .orElseThrow(() -> new jakarta.ws.rs.NotFoundException("Job not found"));
  }

  void authorizeOwner(User user, nl.saxion.e6.recondition.domain.entity.Job job) {
    if (!hasVerifiedRole(user, "administrator")
        && !Objects.equals(job.getOrganizationId(), user.getOrganization().getId())) {
      throw new ForbiddenException("Job access denied");
    }
  }

  void authorizeMutation(User user, nl.saxion.e6.recondition.domain.entity.Job job) {
    if (!Objects.equals(job.getOrganizationId(), user.getOrganization().getId()))
      throw new ForbiddenException("Job access denied");
  }

  void authorizeAssigned(User user, nl.saxion.e6.recondition.domain.entity.Job job) {
    authorizeMutation(user, job);
    if (!Objects.equals(job.getOperatorId(), user.getId()))
      throw new ForbiddenException("Assigned operator required");
  }

  void authorizeHold(User user, nl.saxion.e6.recondition.domain.entity.Job job) {
    authorizeMutation(user, job);
    if (!Objects.equals(job.getOperatorId(), user.getId())
        && !hasVerifiedRole(user, "technician") && !hasVerifiedRole(user, "supervisor")
        && !hasVerifiedRole(user, "administrator"))
      throw new ForbiddenException("Assigned operator or technician required");
  }

  void authorizeEvidence(User user, nl.saxion.e6.recondition.domain.entity.Job job) {
    authorizeMutation(user, job);
    if (!Objects.equals(job.getOperatorId(), user.getId())
        && !hasVerifiedRole(user, "technician") && !hasVerifiedRole(user, "supervisor")
        && !hasVerifiedRole(user, "administrator"))
      throw new ForbiddenException("Assigned operator or technician required");
  }

  org.eclipse.microprofile.jwt.JsonWebToken worker() {
    var token = identity.getToken();
    if (identity.isAnonymous() || !identity.isWorker() || token == null
        || token.getIssuer() == null || token.getIssuer().isBlank() || token.getIssuer().length() > 512
        || token.getSubject() == null || token.getSubject().isBlank() || token.getSubject().length() > 255)
      throw new ForbiddenException("Authenticated worker issuer and subject required");
    return token;
  }

  void requireLegacyJob(nl.saxion.e6.recondition.domain.entity.Job job) {
    if (jobs.hasWorkflowRuntime(job.getId())) {
      throw new jakarta.ws.rs.ClientErrorException("Legacy mutation is not allowed for workflow jobs", 409);
    }
  }

  boolean hasVerifiedRole(User user, String role) {
    var token = tokenMapper.mapToUser(identity.getToken());
    return user.getRoles() != null && token != null && token.getRoles() != null
        && user.getRoles().stream().anyMatch(role::equalsIgnoreCase)
        && token.getRoles().stream().anyMatch(role::equalsIgnoreCase);
  }
}