import { Outlet } from 'react-router-dom';
import PestanasSeccion from '../../../components/PestanasSeccion';

const PESTANAS = [
  { to: '/admin/finanzas', label: 'Finanzas' },
  { to: '/admin/reportes', label: 'Reportes' },
];

const FinanzasUnificada = () => (
  <div className="workspace-page w-full">
    <PestanasSeccion tabs={PESTANAS} ariaLabel="Secciones de finanzas y reportes" />
    <Outlet />
  </div>
);

export default FinanzasUnificada;
