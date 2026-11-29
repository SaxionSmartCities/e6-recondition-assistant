package nl.saxion.e6.recondition.workflows.reconditioner;

/**
 * Output data from the HTTP GET activity.
 *
 * @param responseText The response body as text
 * @param statusCode The HTTP status code
 */
public record ReconditionerGetActivityOutput(String responseText, int statusCode) {}
