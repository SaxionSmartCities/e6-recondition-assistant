package nl.saxion.e6.recondition.domain.support;

public interface Auditable {

  Audit getAudit();

  void setAudit(Audit audit);
}
