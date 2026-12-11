import { NavLink, useMatch } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Avatar, Box, Button, Group, Menu, Text, Title, UnstyledButton } from '@mantine/core';
import Logo from '../../logo/Logo';
import useAuth from '../../../context/useAuth';
import LanguageSwitcher from '../../languageSwitcher/LanguageSwitcher';

function HeaderNavLink({ to, end, children }: { to: string; end?: boolean; children: React.ReactNode }) {
  const active = useMatch({ path: to, end: end ?? false }) !== null;
  return (
    <Button
      component={NavLink}
      to={to}
      end={end}
      variant={active ? 'light' : 'subtle'}
      color={active ? 'brand' : 'slate'}
      size="md"
      px={{ base: 'xs', sm: 'md' }}
      fw={active ? 700 : 600}
    >
      {children}
    </Button>
  );
}

function Header() {
  const { t } = useTranslation();
  const { user, login, logout } = useAuth();

  async function handleLogout() {
    await logout({ redirectUri: window.location.origin });
  }

  const initial = user?.name?.charAt(0).toUpperCase() ?? '?';

  return (
    <Box
      component="header"
      pos="sticky"
      top={0}
      px={{ base: 'sm', sm: 'lg' }}
      py={{ base: 6, sm: 'xs' }}
      bg="white"
      style={{ zIndex: 50, borderBottom: '1px solid var(--mantine-color-slate-2)' }}
    >
      <Group justify="space-between" wrap="nowrap">
        <Group gap="md" wrap="nowrap">
          <Logo />
          <Title order={1} size="h2" fw={700} c="brand.5" m={0}>
            {t('applicationName')}
          </Title>
        </Group>

        {user && (
          <Group component="nav" gap="xs" wrap="nowrap">
            <HeaderNavLink to="/" end>
              {t('menuHome')}
            </HeaderNavLink>
            <HeaderNavLink to="/configurations">{t('configuration.title')}</HeaderNavLink>
          </Group>
        )}

        <Group gap="md" wrap="nowrap">
          <LanguageSwitcher />

          {!user && (
            <Button type="button" variant="default" onClick={() => login()}>
              {t('logIn')}
            </Button>
          )}

          {user && (
            <Menu position="bottom-end" shadow="md" width={230} radius="lg">
              <Menu.Target>
                <UnstyledButton aria-label={t('openUserMenu')} style={{ borderRadius: '50%' }}>
                  <Avatar radius="xl" size={40} color="slate" variant="light" fw={700}>
                    {initial}
                  </Avatar>
                </UnstyledButton>
              </Menu.Target>

              <Menu.Dropdown p="sm">
                <Box px="xs" pb="xs">
                  <Text fw={700} c="slate.9">{user.name}</Text>
                  <Text size="sm" c="slate.6" style={{ overflowWrap: 'anywhere' }}>{user.email}</Text>
                </Box>
                <Menu.Divider />
                <Menu.Item color="danger" onClick={() => void handleLogout()}>
                  {t('logOut')}
                </Menu.Item>
              </Menu.Dropdown>
            </Menu>
          )}
        </Group>
      </Group>
    </Box>
  );
}

export default Header;
