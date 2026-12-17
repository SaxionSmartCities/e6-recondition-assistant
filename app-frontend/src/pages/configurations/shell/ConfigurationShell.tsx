import { Fragment, useState } from 'react';
import {
  ActionIcon,
  Box,
  Burger,
  Divider,
  Drawer,
  Flex,
  Group,
  NavLink,
  Stack,
  Text,
  Tooltip,
} from '@mantine/core';
import { useDisclosure } from '@mantine/hooks';
import { useTranslation } from 'react-i18next';
import { Link, Outlet, useLocation, useSearchParams } from 'react-router-dom';
import {
  AdjustmentsHorizontalIcon,
  ArrowTopRightOnSquareIcon,
  ChevronLeftIcon,
  ChevronRightIcon,
  CpuChipIcon,
  DocumentTextIcon,
  EyeIcon,
  HomeIcon,
  RectangleStackIcon,
  ShieldCheckIcon,
  Squares2X2Icon,
} from '@heroicons/react/24/outline';
import { API_DOCS_URL } from '../../../services/api';

export default function ConfigurationShell() {
  const { t } = useTranslation();
  const location = useLocation();
  const [params] = useSearchParams();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpened, { toggle: toggleMobile, close: closeMobile }] = useDisclosure(false);

  const isFamilies = params.get('view') === 'families';
  const isTypes = params.get('view') === 'types';
  const isDevicesRoute = location.pathname === '/configurations/devices';
  const isSetsDetailsRoute =
    location.pathname.startsWith('/configurations/sets') ||
    location.pathname.startsWith('/configurations/versions');
  const isConfigurationsHub =
    location.pathname === '/configurations' && !isFamilies && !isTypes;

  const navItems = [
    {
      to: '/configurations',
      label: t('configuration.title', 'Configurations'),
      icon: <RectangleStackIcon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active: isConfigurationsHub || isSetsDetailsRoute,
    },
    {
      to: '/configurations/devices',
      label: t('configuration.deviceTypes', 'Device types'),
      icon: <CpuChipIcon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active:
        (isDevicesRoute && !isFamilies) || (location.pathname === '/configurations' && isTypes),
    },
    {
      to: '/configurations/devices?view=families',
      label: t('configuration.deviceFamilies', 'Device families'),
      icon: <Squares2X2Icon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active:
        (isDevicesRoute && isFamilies) || (location.pathname === '/configurations' && isFamilies),
    },
    {
      to: '/configurations/rules',
      label: t('configuration.rules', 'Rules'),
      icon: <ShieldCheckIcon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active: location.pathname.startsWith('/configurations/rules'),
    },
    {
      to: '/configurations/effective',
      label: t('configuration.effective', 'Effective configuration'),
      icon: <AdjustmentsHorizontalIcon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active: location.pathname.startsWith('/configurations/effective'),
    },
    {
      to: '/configurations/preview',
      label: t('preview.nav', 'Workflow preview'),
      icon: <EyeIcon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active: location.pathname.startsWith('/configurations/preview'),
    },
    {
      to: API_DOCS_URL,
      href: API_DOCS_URL,
      label: t('configuration.apiDocs', 'API documentation'),
      icon: <DocumentTextIcon style={{ width: 20, height: 20 }} aria-hidden="true" />,
      active: false,
      external: true,
      dividerBefore: true,
    },
  ];

  const currentActive = navItems.find((item) => item.active) ?? navItems[0];

  return (
    <Flex flex={1} w="100%" direction={{ base: 'column', md: 'row' }} align="stretch">
      {/* Mobile Top Bar */}
      <Box
        hiddenFrom="md"
        px="md"
        py="xs"
        style={{
          borderBottom: '1px solid var(--mantine-color-default-border)',
          backgroundColor: 'var(--mantine-color-body)',
        }}
      >
        <Group justify="space-between">
          <Group gap="xs">
            <Burger
              opened={mobileOpened}
              onClick={toggleMobile}
              size="sm"
              aria-label={t('configuration.title')}
            />
            <Text size="sm" fw={600} c="brand.5">
              {currentActive.label}
            </Text>
          </Group>
          <ActionIcon
            component={Link}
            to="/"
            variant="subtle"
            color="slate"
            size="sm"
            aria-label={t('menuHome', 'Home')}
          >
            <HomeIcon style={{ width: 18, height: 18 }} />
          </ActionIcon>
        </Group>
      </Box>

      {/* Mobile Navigation Drawer */}
      <Drawer
        opened={mobileOpened}
        onClose={closeMobile}
        title={t('configuration.title')}
        hiddenFrom="md"
        size="xs"
      >
        <Stack gap="xs">
          <NavLink
            component={Link}
            to="/"
            label={t('menuHome', 'Home')}
            leftSection={<HomeIcon style={{ width: 20, height: 20 }} aria-hidden="true" />}
            active={location.pathname === '/'}
            color="brand"
            variant={location.pathname === '/' ? 'light' : 'subtle'}
            fw={location.pathname === '/' ? 700 : 500}
            style={{ borderRadius: 'var(--mantine-radius-md)' }}
            aria-label={t('menuHome', 'Home')}
            onClick={closeMobile}
          />

          <Divider my={4} />

          {navItems.map((item) => (
            <Fragment key={item.to}>
              {item.dividerBefore && <Divider my={4} />}
              {item.external ? (
                <NavLink
                  component="a"
                  href={item.href}
                  target="_blank"
                  rel="noopener noreferrer"
                  label={item.label}
                  leftSection={item.icon}
                  rightSection={
                    <ArrowTopRightOnSquareIcon style={{ width: 14, height: 14 }} aria-hidden="true" />
                  }
                  active={item.active}
                  color="brand"
                  variant={item.active ? 'light' : 'subtle'}
                  fw={item.active ? 700 : 500}
                  style={{ borderRadius: 'var(--mantine-radius-md)' }}
                  aria-label={item.label}
                  aria-current={item.active ? 'page' : undefined}
                  onClick={closeMobile}
                />
              ) : (
                <NavLink
                  component={Link}
                  to={item.to}
                  label={item.label}
                  leftSection={item.icon}
                  active={item.active}
                  color="brand"
                  variant={item.active ? 'light' : 'subtle'}
                  fw={item.active ? 700 : 500}
                  style={{ borderRadius: 'var(--mantine-radius-md)' }}
                  aria-label={item.label}
                  aria-current={item.active ? 'page' : undefined}
                  onClick={closeMobile}
                />
              )}
            </Fragment>
          ))}
        </Stack>
      </Drawer>

      {/* Desktop Vertical Sidebar */}
      <Box
        component="nav"
        aria-label={t('configuration.title')}
        visibleFrom="md"
        pos="sticky"
        top={56}
        h="calc(100vh - 56px)"
        w={collapsed ? 68 : 240}
        p="sm"
        style={{
          borderRight: '1px solid var(--mantine-color-default-border)',
          backgroundColor: 'var(--mantine-color-body)',
          flexShrink: 0,
          transition: 'width 150ms ease',
          overflowY: 'auto',
          overflowX: 'hidden',
        }}
      >
        <Group
          justify={collapsed ? 'center' : 'space-between'}
          mb="md"
          px={collapsed ? 0 : 'xs'}
          py="xs"
          wrap="nowrap"
        >
          {!collapsed && (
            <Text size="xs" fw={700} c="dimmed" tt="uppercase" lts={0.5}>
              {t('configuration.title')}
            </Text>
          )}
          <Tooltip
            label={collapsed ? t('configuration.expandSidebar', 'Expand sidebar') : t('configuration.collapseSidebar', 'Collapse sidebar')}
            position="right"
          >
            <ActionIcon
              variant="subtle"
              color="slate"
              size="sm"
              onClick={() => setCollapsed((c) => !c)}
              aria-label={collapsed ? t('configuration.expandSidebar', 'Expand sidebar') : t('configuration.collapseSidebar', 'Collapse sidebar')}
            >
              {collapsed ? (
                <ChevronRightIcon style={{ width: 16, height: 16 }} />
              ) : (
                <ChevronLeftIcon style={{ width: 16, height: 16 }} />
              )}
            </ActionIcon>
          </Tooltip>
        </Group>

        <Stack gap="xs">
          {collapsed ? (
            <Tooltip label={t('menuHome', 'Home')} position="right" withArrow>
              <NavLink
                component={Link}
                to="/"
                leftSection={<HomeIcon style={{ width: 20, height: 20 }} aria-hidden="true" />}
                active={location.pathname === '/'}
                color="brand"
                variant={location.pathname === '/' ? 'light' : 'subtle'}
                fw={location.pathname === '/' ? 700 : 500}
                style={{ borderRadius: 'var(--mantine-radius-md)' }}
                aria-label={t('menuHome', 'Home')}
              />
            </Tooltip>
          ) : (
            <NavLink
              component={Link}
              to="/"
              label={t('menuHome', 'Home')}
              leftSection={<HomeIcon style={{ width: 20, height: 20 }} aria-hidden="true" />}
              active={location.pathname === '/'}
              color="brand"
              variant={location.pathname === '/' ? 'light' : 'subtle'}
              fw={location.pathname === '/' ? 700 : 500}
              style={{ borderRadius: 'var(--mantine-radius-md)' }}
              aria-label={t('menuHome', 'Home')}
            />
          )}

          <Divider my={4} />

          {navItems.map((item) => {
            const navLink = item.external ? (
              <NavLink
                key={item.to}
                component="a"
                href={item.href}
                target="_blank"
                rel="noopener noreferrer"
                label={!collapsed ? item.label : undefined}
                leftSection={item.icon}
                rightSection={
                  !collapsed ? (
                    <ArrowTopRightOnSquareIcon style={{ width: 14, height: 14 }} aria-hidden="true" />
                  ) : undefined
                }
                active={item.active}
                color="brand"
                variant={item.active ? 'light' : 'subtle'}
                fw={item.active ? 700 : 500}
                style={{ borderRadius: 'var(--mantine-radius-md)' }}
                aria-label={item.label}
                aria-current={item.active ? 'page' : undefined}
              />
            ) : (
              <NavLink
                key={item.to}
                component={Link}
                to={item.to}
                label={!collapsed ? item.label : undefined}
                leftSection={item.icon}
                active={item.active}
                color="brand"
                variant={item.active ? 'light' : 'subtle'}
                fw={item.active ? 700 : 500}
                style={{ borderRadius: 'var(--mantine-radius-md)' }}
                aria-label={item.label}
                aria-current={item.active ? 'page' : undefined}
              />
            );

            const wrapped = collapsed ? (
              <Tooltip key={item.to} label={item.label} position="right" withArrow>
                {navLink}
              </Tooltip>
            ) : (
              navLink
            );

            return item.dividerBefore ? (
              <Box key={item.to}>
                <Divider my={4} mb="xs" />
                {wrapped}
              </Box>
            ) : (
              wrapped
            );
          })}
        </Stack>
      </Box>

      {/* Main Content Area */}
      <Box flex={1} style={{ minWidth: 0 }} pb="xl">
        <Outlet />
      </Box>
    </Flex>
  );
}