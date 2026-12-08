package nl.saxion.e6.recondition.domain.entity;

/** An entity that exposes its audit information. */
public interface Auditable {

  Audit getAudit();

  void setAudit(Audit audit);
}
