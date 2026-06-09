package nl.saxion.e6.recondition.workflows.reconditioner;

/**
 * Input data for the HTTP GET activity.
 *
 * @param url The URL to fetch via HTTP GET
 */
public record ReconditionerGetActivityInput(String url) {}
