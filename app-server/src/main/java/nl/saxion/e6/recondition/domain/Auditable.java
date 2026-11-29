package nl.saxion.e6.recondition.domain;

public interface Auditable {

  Audit getAudit();

  void setAudit(Audit audit);
}
