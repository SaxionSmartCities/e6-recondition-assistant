package nl.saxion.e6.recondition.domain.entity;

import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Instant;
import nl.saxion.e6.recondition.security.SecurityIdentity;

/**
 * JPA entity listener to capture auditing information on persisting and updating entities. To get
 * this one flying be sure you configure it as entity listener in the entity to audit.
 *
 * @author Jaap Reitsma
 */
public class AuditListener {

  /**
   * Sets modification and creation date and auditor on the target object in case it implements
   * {@link Auditable} on persist events.
   *
   * @param entity
   */
  @PrePersist
  public void touchForCreate(Object entity) {
    Auditable auditable = (Auditable) entity;
    Audit audit = auditable.getAudit();
    if (audit == null) {
      audit = new Audit();
      auditable.setAudit(audit);
    }
    if (audit.getCreatedAt() == null) {
      audit.setCreatedAt(Instant.now());
    }
    if (audit.getCreatedBy() == null) {
      audit.setCreatedBy(getCurrentUser());
    }
    //		JpaInjectHelper helper = CDI.current().select(JpaInjectHelper.class).get();
    //		target.setCreatedBy(helper.getSecurityIdentity().getRealUser());
    //    audit.setCreatedBy(LoggedUser.get());
    //    target.setCreatedBy(ActiveUser.get().getRealUser());
    //		logger.debug("CreatedBy: " + helper.getSecurityIdentity().getRealUser());
  }

  /**
   * Sets modification and creation date and auditor on the target object in case it implements
   * {@link Auditable} on update events.
   *
   * @param entity
   */
  @PreUpdate
  public void touchForUpdate(Object entity) {
    Auditable auditable = (Auditable) entity;
    Audit audit = auditable.getAudit();
    audit.setModifiedAt(Instant.now());
    User currentUser = getCurrentUser();
    if (currentUser != null || audit.getModifiedBy() == null) {
      audit.setModifiedBy(currentUser);
    }
    //		JpaInjectHelper helper = CDI.current().select(JpaInjectHelper.class).get();
    //		target.setModifiedBy(helper.getSecurityIdentity().getRealUser());
    //    audit.setModifiedBy(ActiveUser.get().getRealUser());
    //		logger.debug("ModifiedBy: " + helper.getSecurityIdentity().getRealUser());
  }

  private User getCurrentUser() {
    SecurityIdentity identity = null;
    try {
      Instance<SecurityIdentity> identities = CDI.current().select(SecurityIdentity.class);
      if (identities.isResolvable()) {
        identity = identities.get();
      }
    } catch (IllegalStateException ex) {
      // CDI is not available, for example during tests, bootstrap, or non-request persistence work.
    }
    return identity != null ? identity.getRealUser() : null;
  }
}
