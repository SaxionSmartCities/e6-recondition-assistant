import { useSearchParams } from 'react-router-dom';
import { ConfigurationsHub } from './ConfigurationsHub';
import { SetsPage } from '../sets/SetsPage';

export function ConfigurationsPage() {
  const [params] = useSearchParams();
  const view = params.get('view');
  const hasDeviceParam = params.has('deviceType') || params.has('deviceFamily');

  if (view === 'families' || view === 'types' || hasDeviceParam) {
    return <SetsPage />;
  }

  return <ConfigurationsHub />;
}
