import { KeycloakLoginOptions } from 'keycloak-js';

export const authConfig: KeycloakLoginOptions = {
  redirectUri: window.location.origin + '/',
  // Do not specify the scope here! It does not always work.
  // scope: 'openid profile',
};
