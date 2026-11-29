import React from 'react';
import { NavLink } from 'react-router-dom';
import { useAuth } from '../context/useAuth';

export const AppMenu: React.FC = () => {
  const { user, login, logout, } = useAuth();
  const email = (user?.email as string) || '';

  return (
    <nav className="navbar navbar-expand-sm navbar-light bg-light">
      <ul className="navbar-nav mr-auto">
        <li className="nav-item">
          <NavLink
            to="/home"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            Home
          </NavLink>
        </li>
        <li className="nav-item">
          <NavLink
            to="/public"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            Public
          </NavLink>
        </li>
        <li className="nav-item">
          <NavLink
            to="/admin1"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            {!user && <span>🔒</span>}
            Admin-1
          </NavLink>
        </li>
        <li className="nav-item">
          <NavLink
            to="/admin2"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            {!user && <span>🔒</span>}
            Admin-2
          </NavLink>
        </li>
      </ul>
      {!user && (
        <button className="btn btn-sm btn-default" onClick={() => login()}>
          Log in
        </button>
      )}
      {user && <span id="email">{email}</span>}
      {user && (
        <button onClick={() => logout()} className="btn btn-link">
          (log out)
        </button>
      )}
    </nav>
  );
};
