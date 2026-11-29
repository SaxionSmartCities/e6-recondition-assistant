package nl.saxion.e6.recondition.workflows.reconditioner;

/**
 * Input data for the HTTP workflow.
 *
 * @param url The URL to fetch via HTTP GET
 */
public record ReconditionerWorkflowInput(String url) {}
