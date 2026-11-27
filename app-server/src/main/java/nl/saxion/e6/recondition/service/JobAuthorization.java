package nl.saxion.e6.recondition.service;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.reconditioner.workflow.JobSearchAttributes;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;

@ApplicationScoped
public class JobAuthorization {
  @Inject private SecurityIdentity identity;
  @Inject private WorkflowClient workflowClient;
  @Inject private OrganizationDao organizations;

  User access(boolean technician) {
    User user = identity.getRealUser();
    if (identity.isAnonymous() || identity.isWorker() || user == null || user.getId() == null
        || user.getStatus() != UserStatusType.ACTIVE || user.getRoles() == null) {
      throw new ForbiddenException("Authenticated active user required");
    }
    boolean admin = hasRole(user, "administrator");
    boolean elevated = admin || hasRole(user, "supervisor") || hasRole(user, "technician");
    if ((!elevated && (technician || !hasRole(user, "operator")))
        || (!admin && (user.getOrganization() == null || user.getOrganization().getId() == null))) {
      throw new ForbiddenException("Insufficient job permissions");
    }
    return user;
  }

  void scope(JobFilter filter, boolean technician) {
    User user = access(technician);
    if (!hasRole(user, "administrator")) {
      Long organizationId = user.getOrganization().getId();
      if (filter.getOrganizationId() != null && !organizationId.equals(filter.getOrganizationId())) {
        throw new ForbiddenException("Organization access denied");
      }
      filter.setOrganizationId(organizationId);
    }
  }

  Organization startOrganization(User user, Long selectedId) {
    boolean admin = hasRole(user, "administrator");
    if (admin && selectedId == null) {
      throw new jakarta.ws.rs.BadRequestException("Administrators must select an organization");
    }
    Long ownId = user.getOrganization() == null ? null : user.getOrganization().getId();
    if (!admin && selectedId != null && !selectedId.equals(ownId)) {
      throw new ForbiddenException("Organization access denied");
    }
    Long targetId = admin ? selectedId : ownId;
    Organization target = organizations.find(targetId)
        .orElseThrow(() -> new jakarta.ws.rs.NotFoundException("Organization not found"));
    if (target.getStatus() != OrgStatusType.ACTIVE) {
      throw new jakarta.ws.rs.BadRequestException("Organization is not active");
    }
    return target;
  }

  User authorizeJob(String jobId, boolean technician) {
    User user = access(technician);
    io.temporal.client.WorkflowExecutionDescription description;
    try {
      description = workflowClient.newUntypedWorkflowStub(jobId).describe();
    } catch (WorkflowNotFoundException e) {
      throw new jakarta.ws.rs.NotFoundException("Job not found", e);
    }
    if (description == null || !ReconditionerWorkflow.class.getSimpleName().equals(description.getWorkflowType())
        || description.getTypedSearchAttributes() == null) {
      throw new ForbiddenException("Job ownership unavailable");
    }
    Long organizationId = description.getTypedSearchAttributes().get(JobSearchAttributes.ORGANIZATION_ID);
    if (organizationId == null || (!hasRole(user, "administrator")
        && !Objects.equals(organizationId, user.getOrganization().getId()))) {
      throw new ForbiddenException("Job access denied");
    }
    return user;
  }

  private boolean hasRole(User user, String role) {
    return user.getRoles().stream().anyMatch(role::equalsIgnoreCase);
  }
}