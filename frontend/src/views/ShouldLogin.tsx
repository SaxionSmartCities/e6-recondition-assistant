import React from 'react';
import { useAuth } from '../context/useAuth';

export const ShouldLogin: React.FC = () => {
  const { login } = useAuth();

  const handleLogin = (e: React.MouseEvent<HTMLAnchorElement>) => {
    e.preventDefault();
    login();
  };

  return (
    <>
      <p className="alert alert-dark">You need to be logged in to view requested page.</p>
      <p>
        Please{' '}
        <a href="#" onClick={handleLogin}>
          log in
        </a>{' '}
        before continuing.</p>
    </>
  );
};
