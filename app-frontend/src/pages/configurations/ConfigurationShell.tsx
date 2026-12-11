import { Container, Group } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { NavLink, Outlet, useSearchParams } from 'react-router-dom';

export default function ConfigurationShell() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const isFamilies = params.get('view') === 'families';

  return <>
    <Container size="lg" pt="lg">
      <Group component="nav" aria-label={t('configuration.title')}>
        <NavLink
          to="/configurations"
          end
          className={({ isActive }) => (isActive && !isFamilies ? 'active' : undefined)}
        >
          {t('configuration.deviceTypes', 'Device types')}
        </NavLink>
        <NavLink
          to="/configurations?view=families"
          className={({ isActive }) => (isActive && isFamilies ? 'active' : undefined)}
        >
          {t('configuration.deviceFamilies', 'Device families')}
        </NavLink>
        <NavLink to="/configurations/rules">{t('configuration.rules', 'Rules')}</NavLink>
        <NavLink to="/configurations/effective">{t('configuration.effective', 'Effective configuration')}</NavLink>
        <NavLink to="/configurations/preview">{t('preview.nav')}</NavLink>
      </Group>
    </Container>
    <Outlet />
  </>;
}