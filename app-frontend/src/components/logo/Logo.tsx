import { Box, Image } from '@mantine/core';
import { Link, LinkProps } from 'react-router-dom';
import logo from '../../assets/img/E6_Logo2.svg';
import { useTranslation } from 'react-i18next';

interface LogoProps {
  onClick?: LinkProps['onClick'];
}

function Logo({ onClick }: LogoProps) {
  const { t } = useTranslation();
  return (
    <Box component={Link} to="/" onClick={onClick} display="flex" h={50} style={{ alignItems: 'center' }}>
      <Image src={logo} alt={t('logo')} h={50} w="auto" radius={4} />
    </Box>
  );
}

export default Logo;
