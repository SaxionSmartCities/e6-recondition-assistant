package nl.saxion.e6.recondition.security;

import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;

class MissingOrganizationException extends InvalidTokenClaimsException {
  MissingOrganizationException() {
    super("No organizations in token");
  }
}