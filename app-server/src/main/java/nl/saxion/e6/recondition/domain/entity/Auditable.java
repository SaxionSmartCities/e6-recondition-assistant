package nl.saxion.e6.recondition.domain.entity;

public interface Auditable {

  Audit getAudit();

  void setAudit(Audit audit);
}
