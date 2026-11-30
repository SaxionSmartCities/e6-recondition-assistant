package nl.saxion.e6.recondition.service.dto;

import nl.saxion.e6.recondition.domain.ConfigSetScopeType;

public record SourceConfiguration(
    Long versionId, Integer versionNumber, Long setId, String displayName, ConfigSetScopeType scope,
    String organizationName) {}