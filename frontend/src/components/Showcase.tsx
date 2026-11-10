import React from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/useAuth';

export const Showcase: React.FC = () => {
  const {
    initialized: isDoneLoading,
    hasValidToken,
    login,
    logout,
    keycloak,
    refresh,
  } = useAuth();

  const isAuthenticated = keycloak.authenticated;
  const accessToken = keycloak.token;
  const refreshToken = keycloak.refreshToken;
  const idToken = keycloak.idToken;
  const canActivateProtectedRoutes = isAuthenticated && isDoneLoading;
  const identityClaims = keycloak.idTokenParsed;

  const handleReload = () => {
    window.location.reload();
  };

  const handleClearStorage = () => {
    localStorage.clear();
    sessionStorage.clear();
  };

  return (
    <div className="container-fluid mt-2">
      <p>
        You can <Link to="/url-without-route">go to a url without a route</Link> to see the
        fallback route.
      </p>
      <hr />
      <p>
        <button className="btn btn-success mr-1" onClick={() => login()}>
          login
        </button>
        <button className="btn btn-primary mr-1" onClick={() => logout()}>
          logout
        </button>
      </p>
      <p>
        <button className="btn btn-warning mr-1" onClick={() => refresh()}>
          force silent refresh
        </button>
        <button className="btn btn-secondary mr-1" onClick={handleReload}>
          reload page
        </button>
        <button className="btn btn-danger mr-1" onClick={handleClearStorage}>
          clear storage
        </button>
      </p>
      <hr />
      <table className="table table-bordered table-sm table-props">
        <tbody>
          <tr>
            <th>IsAuthenticated</th>
            <td>
              <code id="isAuthenticated">{String(isAuthenticated)}</code>
            </td>
          </tr>
          <tr>
            <th>HasValidToken</th>
            <td>
              <code id="hasValidToken">{String(hasValidToken())}</code>
            </td>
          </tr>
          <tr>
            <th>IsDoneLoading</th>
            <td>
              <code id="isDoneLoading">{String(isDoneLoading)}</code>
            </td>
          </tr>
          <tr>
            <th>CanActivateProtectedRoutes</th>
            <td>
              <code id="canActivateProtectedRoutes">
                {String(canActivateProtectedRoutes)}
              </code>
            </td>
          </tr>
          <tr>
            <th>IdentityClaims</th>
            <td className="pre">
              <code id="identityClaims">
                {identityClaims ? JSON.stringify(identityClaims, null, 2) : ''}
              </code>
            </td>
          </tr>
          <tr>
            <th>RefreshToken</th>
            <td>
              <code className="break-all">{refreshToken || ''}</code>
            </td>
          </tr>
          <tr>
            <th>AccessToken</th>
            <td>
              <code className="break-all">{accessToken || ''}</code>
            </td>
          </tr>
          <tr>
            <th>IdToken</th>
            <td>
              <code className="break-all">{idToken || ''}</code>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  );
};
