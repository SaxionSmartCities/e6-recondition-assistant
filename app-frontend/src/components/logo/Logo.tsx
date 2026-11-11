import { Link, LinkProps } from 'react-router-dom';
import logo from '../../assets/logo-sc.jpg';
import './Logo.scss';
import { useTranslation } from 'react-i18next'

interface LogoProps {
  onClick?: LinkProps['onClick'];
}

function Logo({ onClick }: LogoProps) {
  const { t } = useTranslation()
  return (
    <Link to="/" className="logo" onClick={onClick}>
      <img src={logo} alt={t('logo')} className="logo__image" />
    </Link>
  );
}

export default Logo;
