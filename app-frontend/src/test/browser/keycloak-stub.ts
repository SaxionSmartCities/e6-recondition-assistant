// Only loaded by the isolated browser-test Vite configuration.
export default class TestKeycloak {
  authenticated = true;
  token = import.meta.env.VITE_BROWSER_TEST_TOKEN as string;
  tokenParsed = JSON.parse(atob(this.token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
  init = async () => true;
  updateToken = async () => false;
  isTokenExpired = () => false;
  clearToken = () => { this.authenticated = false; this.token = ''; };
  login = async () => {};
  logout = async () => {};
  register = async () => {};
}
