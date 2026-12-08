package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Persistence entity representing a staged workflow evidence lock. */
@Entity
@Table(name = "staged_workflow_evidence_lock")
public class StagedWorkflowEvidenceLock {
  /** Identifier of the lock row. */
  @Id private int id;

  protected StagedWorkflowEvidenceLock() {}
}