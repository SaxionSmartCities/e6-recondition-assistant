import { Container, createTheme, MantineColorsTuple, rem } from '@mantine/core';

export const brand: MantineColorsTuple = [
  '#eef4ff',
  '#dbe7fe',
  '#b9d1fd',
  '#85b3fc',
  '#5b93fa',
  '#467ff7', // primary base ($primary-color)
  '#2a64ea',
  '#1d4ecc',
  '#183ea5',
  '#183584',
];

export const secondary: MantineColorsTuple = [
  '#fffde7',
  '#fff9c4',
  '#fff59d',
  '#fff176',
  '#ffee58',
  '#f5c400', // secondary base ($secondary-color)
  '#f57f17',
  '#e65100',
  '#bf360c',
  '#8d2500',
];

export const tertiary: MantineColorsTuple = [
  '#f0f9fc',
  '#def2f8',
  '#c2e7f3',
  '#9fd8ec',
  '#85cee4', // tertiary base ($tertiary-color)
  '#5ebad7',
  '#3ea0c1',
  '#2f82a0',
  '#2b6a82',
  '#27586d',
];

export const slate: MantineColorsTuple = [
  '#f8fafc',
  '#f1f5f9',
  '#e2e8f0',
  '#cbd5e1',
  '#94a3b8',
  '#64748b',
  '#475569',
  '#334155',
  '#1e293b',
  '#0f172a',
];

export const danger: MantineColorsTuple = [
  '#fef2f2',
  '#fee2e2',
  '#fecaca',
  '#fca5a5',
  '#f87171',
  '#db0651',
  '#dc2626',
  '#b91c1c',
  '#991b1b',
  '#7f1d1d',
];

export const warning: MantineColorsTuple = [
  '#fffbeb',
  '#fef3c7',
  '#fde68a',
  '#fcd34d',
  '#fbbf24',
  '#f59e0b',
  '#d97706',
  '#b45309',
  '#92400e',
  '#78350f',
];

const CONTAINER_SIZES: Record<string, string> = {
  xxl: rem(1800),
};

export const theme = createTheme({
  primaryColor: 'brand',
  fontFamily: "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif",
  colors: {
    brand,
    secondary,
    tertiary,
    slate,
    danger,
    warning,
  },
  defaultRadius: 'md',
  cursorType: 'pointer',
  components: {
    Container: Container.extend({
      vars: (_, { size }) => ({
        root: {
          '--container-size':
            size !== undefined && size in CONTAINER_SIZES ? CONTAINER_SIZES[size] : undefined,
        },
      }),
    }),
  },
});
