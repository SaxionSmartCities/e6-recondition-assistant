import { useEffect, type ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/useAuth';
import { toast } from 'react-toastify';

export interface ProtectedRouteProps {
  children: ReactNode;
}

export function ProtectedRoute({ children }: ProtectedRouteProps): ReactNode {
  const { user, loading, initialized, initAuth, login } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    void initAuth();
  }, [initAuth]);

  useEffect(() => {
    if (initialized && !loading && !user) {
      toast.error('You are not logged in');
      navigate('/', { replace: true });
      // Redirect to Keycloak and return to current location after login
      // void login({
      //   redirectUri: window.location.origin + location.pathname + location.search + location.hash,
      // });
    }
  }, [initialized, loading, user, login, location, navigate]);

  // 1. Wait for Keycloak initialization/SSO check to finish
  if (!initialized || loading) return null;

  // 2. While redirecting unauthenticated user to Keycloak
  if (!user) return null;

  // 3. Role-based authorization checks for authenticated users
  // Not needed now

  return children;
}

export default ProtectedRoute;
