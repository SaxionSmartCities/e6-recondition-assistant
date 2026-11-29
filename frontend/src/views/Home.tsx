import React, { useEffect, useState } from 'react';
import { apiService } from '../services/api.service';

export const Home: React.FC = () => {
  const [apiResponse, setApiResponse] = useState<string>('');

  useEffect(() => {
    let isMounted = true;
    apiService.getDeviceCategories().then((res) => {
      if (isMounted) {
        setApiResponse(res);
      }
    });
    return () => {
      isMounted = false;
    };
  }, []);

  return (
    <p className="alert alert-info">
      This is the <strong>🏠 HOME</strong> component. - {apiResponse}
    </p>
  );
};
