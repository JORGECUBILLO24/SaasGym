import { Outlet, useLocation } from 'react-router-dom';
import PestanasSeccion from '../../../components/PestanasSeccion';

const TiendaUnificada = () => {
  const { pathname } = useLocation();
  const tabs = [
    { to: '/admin/tienda/inventario', label: 'Inventario' },
    { to: '/admin/tienda/ventas', label: 'Ventas en mostrador' },
    { to: '/admin/tienda/pedidos', label: 'Pedidos de la app' },
  ];

  return (
    <div className="workspace-page w-full">
      <PestanasSeccion tabs={tabs} ariaLabel="Secciones de la tienda" />
      <div key={pathname}>
        <Outlet />
      </div>
    </div>
  );
};

export default TiendaUnificada;
