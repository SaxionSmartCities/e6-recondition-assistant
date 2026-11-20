import { Link, LinkProps } from 'react-router-dom';
import logo from '../../assets/img/E6_Logo2.svg';
import { useTranslation } from 'react-i18next';

interface LogoProps {
  onClick?: LinkProps['onClick'];
}

function Logo({ onClick }: LogoProps) {
  const { t } = useTranslation();
  return (
    <Link to="/" className="flex items-center gap-3.5 cursor-pointer h-[3.125rem]" onClick={onClick}>
      <img src={logo} alt={t('logo')} className="h-[3.125rem] rounded-[4px]" />
    </Link>
  );
}

export default Logo;
