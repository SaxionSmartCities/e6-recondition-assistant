package nl.saxion.e6.recondition.mapping;

/** Values returned by configuration-set writes after the transaction has assigned a version. */
public record ConfigurationSetWriteResult(Long id, String displayName, Long recordVersion) {}