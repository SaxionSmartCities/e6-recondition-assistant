package nl.saxion.e6.reconditioner.workflow;

import java.util.List;
import java.util.Map;

/**
 * Payload submitted by an operator to complete or advance a step.
 *
 * @param stepKey The step key being completed
 * @param operatorId ID of the operator submitting the action
 * @param answers Map of answers keyed by ruleKey
 * @param assetReferences Optional list of uploaded photo URIs / asset IDs
 * @param operatorNotes Optional notes or observations added by the operator
 */
public record StepSubmission(
    String stepKey,
    Long operatorId,
    Map<String, Object> answers,
    List<String> assetReferences,
    String operatorNotes) {}
