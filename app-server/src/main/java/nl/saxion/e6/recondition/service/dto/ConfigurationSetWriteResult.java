package nl.saxion.e6.recondition.service.dto;

/** Values returned by configuration-set writes after the transaction has assigned a version. */
public record ConfigurationSetWriteResult(Long id, String displayName, Long recordVersion) {}