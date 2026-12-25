import { Outlet } from 'react-router-dom';
import PestanasSeccion from '../../../components/PestanasSeccion';
import { useIncluye, usePermisos } from '../../../context/ModulosContext';

const PESTANAS = [
  { to: '/admin/finanzas', label: 'Finanzas', modulo: 'FINANZAS' },
  { to: '/admin/reportes', label: 'Reportes', modulo: 'REPORTES' },
];

const FinanzasUnificada = () => {
  const incluye = useIncluye();
  const { puede } = usePermisos();
  // El permiso se llama igual que la parte del plan.
  const pestanas = PESTANAS.filter(({ modulo }) => incluye(modulo) && puede(modulo));
  return (
    <div className="workspace-page w-full">
      {pestanas.length > 1 && <PestanasSeccion tabs={pestanas} ariaLabel="Secciones de finanzas y reportes" />}
      <Outlet />
    </div>
  );
};

export default FinanzasUnificada;
