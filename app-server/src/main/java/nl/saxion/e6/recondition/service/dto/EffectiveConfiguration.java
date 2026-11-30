package nl.saxion.e6.recondition.service.dto;

import java.util.List;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;

public record EffectiveConfiguration(
    WorkflowConfig workflowConfig, List<SourceConfiguration> sourceConfigurations) {}