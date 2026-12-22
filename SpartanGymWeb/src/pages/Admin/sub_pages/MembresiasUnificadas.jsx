import { Outlet, useLocation } from 'react-router-dom';
import PestanasSeccion from '../../../components/PestanasSeccion';

const MembresiasUnificadas = () => {
  const { pathname } = useLocation();
  const tabs = [
    { to: '/admin/membresias/planes', label: 'Membresías' },
    { to: '/admin/membresias/renovaciones', label: 'Renovaciones' },
    { to: '/admin/membresias/transferencias', label: 'Transferencias por validar' },
  ];

  return (
    <div className="workspace-page w-full">
      <PestanasSeccion tabs={tabs} ariaLabel="Secciones de membresías" />
      <div key={pathname}>
        <Outlet />
      </div>
    </div>
  );
};

export default MembresiasUnificadas;
