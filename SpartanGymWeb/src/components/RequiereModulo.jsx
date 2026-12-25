import { Link, Outlet, useLocation } from 'react-router-dom';
import { useIncluye } from '../context/ModulosContext';
import { nombreModulo } from '../utils/modulosPlan';
import { Encabezado, Pantalla } from './pantalla/Pantalla';

/** Quien llega con un enlace guardado a una parte que su plan no trae ve por qué no está. */
const RequiereModulo = ({ modulo }) => {
  const incluye = useIncluye();
  const enAdmin = useLocation().pathname.startsWith('/admin');
  if (incluye(modulo)) return <Outlet />;
  return (
    <Pantalla>
      <Encabezado
        titulo={`${nombreModulo(modulo)} no viene en tu plan`}
        detalle="Lo que ya habías guardado sigue ahí: vuelve a verse si tu plan la incluye."
      >
        {enAdmin && <Link to="/admin/configuracion/plan" className="pantalla-boton">Ver mi plan</Link>}
      </Encabezado>
    </Pantalla>
  );
};

export default RequiereModulo;
