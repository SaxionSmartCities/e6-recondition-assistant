package nl.saxion.e6.recondition.service.dto;

public record DraftVersionWriteResult(Long id, Integer versionNumber, Integer recordVersion) {
  public DraftVersionWriteResult(Long id, Integer versionNumber) {
    this(id, versionNumber, null);
  }
}