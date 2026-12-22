import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { LogOut } from 'lucide-react';
import ControlSesion from '../../components/ControlSesion';
import { authStorage, cerrarSesionServidor } from '../../services/api';
import { cerrarSesionActual } from '../../utils/cuentaActual';
import { ROL_PLATAFORMA, rutaAcceso } from '../../utils/rutasPorRol';
import { COLORES_PLATAFORMA } from './coloresPlataforma';
import './plataforma.css';

const RUTA_ACCESO = rutaAcceso(ROL_PLATAFORMA);

/** El panel de quien administra la plataforma. No carga la marca ni las sucursales de ningún gimnasio. */
const PlataformaLayout = () => {
  const navigate = useNavigate();
  // El detalle de un gimnasio es parte de «Gimnasios».
  const registrando = useLocation().pathname.startsWith('/plataforma/registrar');
  const correo = authStorage.getUser()?.email;

  const cerrarSesion = () => {
    cerrarSesionServidor();
    cerrarSesionActual('manual');
    navigate(RUTA_ACCESO, { replace: true });
  };

  return (
    <div style={COLORES_PLATAFORMA} className="plataforma admin-theme">
      <a href="#contenido-plataforma" className="skip-navigation">Saltar al contenido</a>
      <header className="pf-cabecera">
        <p className="pf-marca">Plataforma SaasGym</p>
        <nav aria-label="Plataforma" className="pf-menu">
          <Link to="/plataforma" aria-current={registrando ? undefined : 'page'}>Gimnasios</Link>
          <Link to="/plataforma/registrar" aria-current={registrando ? 'page' : undefined}>Registrar gimnasio</Link>
        </nav>
        <div className="pf-cuenta">
          {correo && <span>{correo}</span>}
          <button type="button" onClick={cerrarSesion} className="pf-boton pf-boton-chico"><LogOut size={16} aria-hidden="true" /> Cerrar sesión</button>
        </div>
      </header>
      <main id="contenido-plataforma" tabIndex={-1} className="pf-contenido"><Outlet /></main>
      <ControlSesion rutaLogin={RUTA_ACCESO} />
    </div>
  );
};

export default PlataformaLayout;
