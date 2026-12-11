import { Box, Image } from '@mantine/core';
import { Link, LinkProps } from 'react-router-dom';
import logo from '../../assets/img/E6_Logo2.svg';
import logoDark from '../../assets/img/E6_Logo2-dark.svg';
import { useTranslation } from 'react-i18next';

interface LogoProps {
  onClick?: LinkProps['onClick'];
}

function Logo({ onClick }: LogoProps) {
  const { t } = useTranslation();
  return (
    <Box component={Link} to="/" onClick={onClick} display="flex" h={50} style={{ alignItems: 'center' }}>
      {/* Mantine hides the image that does not match the colour scheme with CSS, so only one is shown or announced. */}
      <Image src={logo} alt={t('logo')} h={50} w="auto" radius={4} darkHidden />
      <Image src={logoDark} alt={t('logo')} h={50} w="auto" radius={4} lightHidden />
    </Box>
  );
}

export default Logo;
