import React, { useEffect, useRef } from 'react';
import { useLocation, Outlet } from 'react-router-dom';
import { useAuth } from '../context/useAuth';

export interface ForcedLoginRouteProps {
  children?: React.ReactNode;
}

export const ForcedLoginRoute: React.FC<ForcedLoginRouteProps> = ({ children }) => {
  const { user, initialized, login } = useAuth();
  const location = useLocation();
  const loginTriggeredRef = useRef(false);

  useEffect(() => {
    if (initialized && !user && !loginTriggeredRef.current) {
      loginTriggeredRef.current = true;
      login({ redirectUri: window.location.origin + location.pathname + location.search });
    }
  }, [initialized, user, location, login]);

  if (!initialized || !user) {
    return (
      <div className="authenticating-loader">
        <div>Redirecting to login...</div>
      </div>
    );
  }

  return children ? <>{children}</> : <Outlet />;
};
