package nl.saxion.e6.recondition.domain.support;

import jakarta.inject.Inject;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Instant;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.slf4j.Logger;

/**
 * JPA entity listener to capture auditing information on persisting and updating entities. To get
 * this one flying be sure you configure it as entity listener in the entity to audit.
 *
 * <p>The CDI Injection does not seem to work with Wildfly 30. Unknown why not. Instead we use a
 * helper class to retrieve the injected security identity. The logger injection does seem to work
 * however.
 *
 * @author Jaap Reitsma
 */
public class AuditListener {
  @Inject private Logger logger;
  @Inject private SecurityIdentity securityIdentity;

  /**
   * Sets modification and creation date and auditor on the target object in case it implements
   * {@link Auditable} on persist events.
   *
   * @param auditable
   */
  @PrePersist
  public void touchForCreate(Auditable auditable) {
    Audit audit = auditable.getAudit();
    if (audit == null) {
      audit = new Audit();
      auditable.setAudit(audit);
    }
    audit.setCreatedAt(Instant.now());
    audit.setCreatedBy(securityIdentity.getRealUser());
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
   * @param auditable
   */
  @PreUpdate
  public void touchForUpdate(Auditable auditable) {
    Audit audit = auditable.getAudit();
    audit.setModifiedAt(Instant.now());
    audit.setModifiedBy(securityIdentity.getRealUser());
    //		JpaInjectHelper helper = CDI.current().select(JpaInjectHelper.class).get();
    //		target.setModifiedBy(helper.getSecurityIdentity().getRealUser());
    //    audit.setModifiedBy(ActiveUser.get().getRealUser());
    //		logger.debug("ModifiedBy: " + helper.getSecurityIdentity().getRealUser());
  }
}
