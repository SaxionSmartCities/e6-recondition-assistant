package nl.saxion.e6.recondition.exceptions;

public class InvalidTokenClaimsException extends RuntimeException {
    public InvalidTokenClaimsException(String message) {
        super(message);
    }
}
