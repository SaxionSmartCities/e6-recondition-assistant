package nl.saxion.e6.recondition.domain.support;

public interface Auditable extends AuditableCreate {

  Audit getAudit();

  void setAudit(Audit audit);
}
