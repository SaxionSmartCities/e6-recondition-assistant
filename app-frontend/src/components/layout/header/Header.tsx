import { NavLink } from 'react-router-dom';
import './Header.scss';
import Logo from '../../logo/Logo';
import { useState } from 'react';
import useAuth from '../../../context/useAuth';
import { useTranslation } from 'react-i18next';
import LanguageSwitcher from '../../languageSwitcher/LanguageSwitcher';

function Header() {
  const { t } = useTranslation();
  const [isMenuOpen, setIsMenuOpen] = useState(false);
  const { user, login, logout } = useAuth();

  async function handleLogout() {
    setIsMenuOpen(false);
    await logout({ redirectUri: window.location.origin });
  }

  const initial = user?.name?.charAt(0).toUpperCase() ?? '?';

  return (
    <header className="header">
      <div className="header__brand">
        <Logo />
        <h1 className="header__title">{t('applicationName')}</h1>
      </div>

      {user && (
        <nav className="header__nav">
          <NavLink
            to="/"
            className={({ isActive }) => `header__nav-link ${isActive ? 'header__nav-link--active' : ''}`}
            end
          >
            {t('menuHome')}
          </NavLink>
          <NavLink
            to="/sessions"
            className={({ isActive }) => `header__nav-link ${isActive ? 'header__nav-link--active' : ''}`}
          >
            {t('menuSessions')}
          </NavLink>
          <NavLink
            to="/prompts"
            className={({ isActive }) => `header__nav-link ${isActive ? 'header__nav-link--active' : ''}`}
          >
            {t('menuPrompts')}
          </NavLink>
        </nav>
      )}

      <div className="header__actions">
        <LanguageSwitcher />

        {!user && (
          <button className="login-button" onClick={() => login()}>
            {t('logIn')}
          </button>
        )}

        {user && (
          <div className="profile-menu">
            <button
              type="button"
              className="profile-button"
              onClick={() => setIsMenuOpen(!isMenuOpen)}
              aria-label={t('openUserMenu')}
            >
              <div className="profile-placeholder">{initial}</div>
            </button>

            {isMenuOpen && (
              <div className="profile-dropdown">
                <p className="profile-name">{user.name}</p>
                <p className="profile-email">{user.email}</p>
                <button type="button" className="logout-button" onClick={handleLogout}>
                  {t('logOut')}
                </button>
              </div>
            )}
          </div>
        )}
      </div>
    </header>
  );
}

export default Header;
