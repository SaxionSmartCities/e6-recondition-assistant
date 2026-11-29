package nl.saxion.e6.reconditioner.workflow;

/**
 * Output data from the HTTP GET activity.
 *
 * @param responseText The response body as text
 * @param statusCode The HTTP status code
 */
public record ReconditionerGetActivityOutput(String responseText, int statusCode) {}
