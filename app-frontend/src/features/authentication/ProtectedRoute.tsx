import { useEffect, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { Center, Loader } from '@mantine/core';
import { toast } from 'react-toastify';
import { useAuth } from '../../context/useAuth';

export interface ProtectedRouteProps {
  /** Content to protect; when omitted, the matched child route is rendered. */
  children?: ReactNode;
}

/**
 * Renders its content only for a signed-in user. A visitor without a Keycloak session is sent to the
 * Keycloak login and returns to the requested page; a Keycloak session without a usable application
 * user (for example, no valid organization claim) is sent to the landing page.
 * This is a convenience for the user: the backend remains the security boundary.
 */
export function ProtectedRoute({ children }: ProtectedRouteProps): ReactNode {
  const { user, loading, initialized, keycloak, login } = useAuth();
  const { t } = useTranslation();
  const location = useLocation();
  const ready = initialized && !loading;
  const signedOut = ready && !user && !keycloak.authenticated;
  const noAccess = ready && !user && Boolean(keycloak.authenticated);

  useEffect(() => {
    if (signedOut) {
      void login({ redirectUri: window.location.origin + location.pathname + location.search + location.hash });
    }
  }, [signedOut, login, location]);

  useEffect(() => {
    if (noAccess) toast.error(t('noAccess'));
  }, [noAccess, t]);

  if (noAccess) return <Navigate to="/" replace />;
  if (!user) {
    return (
      <Center py="xl">
        <Loader aria-label={t('busy')} />
      </Center>
    );
  }
  return children ?? <Outlet />;
}

export default ProtectedRoute;
