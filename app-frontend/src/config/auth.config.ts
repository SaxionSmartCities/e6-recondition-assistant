import { KeycloakLoginOptions } from 'keycloak-js';

export const authConfig: KeycloakLoginOptions = {
  redirectUri: window.location.origin + (import.meta.env.BASE_URL || '/'),
  // Do not specify the scope here! It does not always work.
};
