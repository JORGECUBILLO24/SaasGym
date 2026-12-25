import { Outlet, useOutletContext } from 'react-router-dom';
import { AvisoCarga } from '../../../components/pantalla/Estados';
import { Encabezado, Pantalla } from '../../../components/pantalla/Pantalla';
import { usePermisos } from '../../../context/ModulosContext';

/** El inicio son las cifras del negocio. Quien no puede verlas entra directo a lo suyo. */
const InicioSegunPuesto = () => {
  const { puede, puesto, listo } = usePermisos();
  const contexto = useOutletContext();
  if (!listo) return <AvisoCarga>Cargando…</AvisoCarga>;
  if (puede('REPORTES')) return <Outlet context={contexto} />;
  return (
    <Pantalla>
      <Encabezado titulo={puesto} detalle="En el menú está lo que tu puesto puede hacer. Si te falta algo, pídeselo a administración." />
    </Pantalla>
  );
};

export default InicioSegunPuesto;
