import React, { useEffect, useState } from 'react';
import { apiService } from '../services/api.service';
import { useAuth } from '../context/useAuth';

export const Admin2: React.FC = () => {
  const { keycloak } = useAuth();
  const accessToken = keycloak.token;
  const [apiResponse, setApiResponse] = useState<string>('');

  useEffect(() => {
    let isMounted = true;
    apiService.getProtectedApiResponse(accessToken).then((res) => {
      if (isMounted) {
        setApiResponse(res);
      }
    });
    return () => {
      isMounted = false;
    };
  }, [accessToken]);

  return (
    <p className="alert alert-danger">
      This is the <strong>🔧 ADMIN 2</strong> component. It will redirect you to login if needed. -{' '}
      {apiResponse}
    </p>
  );
};
