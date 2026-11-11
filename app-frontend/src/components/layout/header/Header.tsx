import { NavLink } from 'react-router-dom';
import Logo from '../../logo/Logo';
import useAuth from '../../../context/useAuth';
import { useTranslation } from 'react-i18next';
import LanguageSwitcher from '../../languageSwitcher/LanguageSwitcher';
import { Menu, UnstyledButton } from '@mantine/core';

function Header() {
  const { t } = useTranslation();
  const { user, login, logout } = useAuth();

  async function handleLogout() {
    await logout({ redirectUri: window.location.origin });
  }

  const initial = user?.name?.charAt(0).toUpperCase() ?? '?';

  return (
    <header className="sticky top-0 z-50 flex items-center justify-between px-6 py-2 bg-white border-b border-slate-200 sm:px-3 sm:py-1.5">
      <div className="flex items-center gap-4 sm:gap-2">
        <Logo />
        <h1 className="m-0 font-sans text-2xl font-bold text-brand-500 sm:text-xl">{t('applicationName')}</h1>
      </div>

      {user && (
        <nav className="flex items-center gap-2">
          <NavLink
            to="/"
            className={({ isActive }) =>
              `no-underline font-semibold text-base px-4 py-2 rounded-md transition-colors duration-200 sm:px-2 sm:py-1 sm:text-sm ${
                isActive
                  ? 'text-brand-500 bg-brand-500/15 font-bold'
                  : 'text-slate-600 hover:text-brand-500 hover:bg-brand-500/10'
              }`
            }
            end
          >
            {t('menuHome')}
          </NavLink>
          <NavLink
            to="/sessions"
            className={({ isActive }) =>
              `no-underline font-semibold text-base px-4 py-2 rounded-md transition-colors duration-200 sm:px-2 sm:py-1 sm:text-sm ${
                isActive
                  ? 'text-brand-500 bg-brand-500/15 font-bold'
                  : 'text-slate-600 hover:text-brand-500 hover:bg-brand-500/10'
              }`
            }
          >
            {t('menuSessions')}
          </NavLink>
          <NavLink
            to="/prompts"
            className={({ isActive }) =>
              `no-underline font-semibold text-base px-4 py-2 rounded-md transition-colors duration-200 sm:px-2 sm:py-1 sm:text-sm ${
                isActive
                  ? 'text-brand-500 bg-brand-500/15 font-bold'
                  : 'text-slate-600 hover:text-brand-500 hover:bg-brand-500/10'
              }`
            }
          >
            {t('menuPrompts')}
          </NavLink>
        </nav>
      )}

      <div className="flex items-center gap-4">
        <LanguageSwitcher />

        {!user && (
          <button
            type="button"
            className="w-full px-3 py-2 text-left bg-slate-50 text-slate-900 rounded-lg text-[15px] cursor-pointer transition-colors duration-200 hover:bg-brand-500/10 hover:text-brand-500"
            onClick={() => login()}
          >
            {t('logIn')}
          </button>
        )}

        {user && (
          <Menu position="bottom-end" shadow="md" width={230} radius="lg">
            <Menu.Target>
              <UnstyledButton
                className="flex items-center justify-center w-10 h-10 font-bold text-base transition-transform duration-200 rounded-full cursor-pointer bg-slate-200 text-slate-900 hover:scale-105"
                aria-label={t('openUserMenu')}
              >
                {initial}
              </UnstyledButton>
            </Menu.Target>

            <Menu.Dropdown className="p-4 bg-white border border-slate-200 rounded-[18px] shadow-xl">
              <p className="m-0 font-bold text-slate-900">{user.name}</p>
              <p className="mt-1.5 mb-3.5 text-sm text-slate-600 break-words">{user.email}</p>
              <button
                type="button"
                className="w-full p-2.5 text-left border-none rounded-lg bg-slate-50 text-slate-900 cursor-pointer text-[15px] transition-colors duration-200 hover:bg-red-50 hover:text-danger-500"
                onClick={handleLogout}
              >
                {t('logOut')}
              </button>
            </Menu.Dropdown>
          </Menu>
        )}
      </div>
    </header>
  );
}

export default Header;
