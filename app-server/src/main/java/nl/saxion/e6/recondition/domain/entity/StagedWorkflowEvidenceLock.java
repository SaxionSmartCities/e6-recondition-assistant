package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "staged_workflow_evidence_lock")
public class StagedWorkflowEvidenceLock {
  @Id private int id;

  protected StagedWorkflowEvidenceLock() {}
}