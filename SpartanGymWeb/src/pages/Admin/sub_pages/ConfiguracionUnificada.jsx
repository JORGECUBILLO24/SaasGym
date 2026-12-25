import { useEffect, useRef } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import PestanasSeccion from '../../../components/PestanasSeccion';
import { SIN_PUESTO, useIncluye, usePermisos } from '../../../context/ModulosContext';

const PESTANAS = [
  { to: '/admin/configuracion', label: 'Gimnasio y marca' },
  { to: '/admin/configuracion/mi-pagina', label: 'Mi página', modulo: 'PAGINA' },
  { to: '/admin/configuracion/sucursales', label: 'Sucursales' },
  { to: '/admin/configuracion/horario', label: 'Horario' },
  { to: '/admin/configuracion/rachas', label: 'Rachas', permiso: 'PLANES' },
  { to: '/admin/configuracion/facturacion', label: 'Facturación', permiso: SIN_PUESTO },
  { to: '/admin/configuracion/conexiones', label: 'Puertas y sistemas', permiso: SIN_PUESTO },
  { to: '/admin/configuracion/plan', label: 'Mi plan' },
];

const ConfiguracionUnificada = () => {
  const contenedor = useRef(null);
  const { pathname } = useLocation();
  const incluye = useIncluye();
  const { puede } = usePermisos();

  // En celular las pestañas no caben todas: la abierta tiene que quedar a la vista.
  useEffect(() => {
    contenedor.current?.querySelector('[aria-current="page"]')?.scrollIntoView?.({ block: 'nearest', inline: 'center' });
  }, [pathname]);

  return (
    <div ref={contenedor} className="workspace-page w-full">
      <PestanasSeccion tabs={PESTANAS.filter(({ modulo, permiso }) => incluye(modulo) && puede(permiso))} ariaLabel="Secciones de configuración" />
      <Outlet />
    </div>
  );
};

export default ConfiguracionUnificada;
