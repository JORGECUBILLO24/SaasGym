import { Outlet } from 'react-router-dom';
import PestanasSeccion from '../../../components/PestanasSeccion';
import { SIN_PUESTO, usePermisos } from '../../../context/ModulosContext';

const PESTANAS = [
  { to: '/admin/usuarios', label: 'Personal', permiso: SIN_PUESTO },
  { to: '/admin/usuarios/puestos', label: 'Puestos', permiso: SIN_PUESTO },
  { to: '/admin/usuarios/historial', label: 'Historial', permiso: 'HISTORIAL' },
];

const PersonalUnificado = () => {
  const { puede } = usePermisos();
  const pestanas = PESTANAS.filter(({ permiso }) => puede(permiso));
  return (
    <div className="workspace-page w-full">
      {pestanas.length > 1 && <PestanasSeccion tabs={pestanas} ariaLabel="Secciones de personal" />}
      <Outlet />
    </div>
  );
};

export default PersonalUnificado;
