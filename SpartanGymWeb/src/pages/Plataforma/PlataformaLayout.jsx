import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { LogOut } from 'lucide-react';
import ControlSesion from '../../components/ControlSesion';
import { authStorage, cerrarSesionServidor } from '../../services/api';
import { cerrarSesionActual } from '../../utils/cuentaActual';
import { ROL_PLATAFORMA, rutaAcceso } from '../../utils/rutasPorRol';
import { COLORES_PLATAFORMA } from './coloresPlataforma';
import './plataforma.css';

const RUTA_ACCESO = rutaAcceso(ROL_PLATAFORMA);
const RUTA_CUENTA = '/plataforma/cuenta';
const SECCIONES = [
  { ruta: '/plataforma', nombre: 'Gimnasios' },
  { ruta: '/plataforma/planes', nombre: 'Planes' },
  { ruta: '/plataforma/promociones', nombre: 'Promociones' },
  { ruta: '/plataforma/pagina-principal', nombre: 'Página principal' },
  { ruta: '/plataforma/registrar', nombre: 'Registrar gimnasio' },
  { ruta: '/plataforma/sistema', nombre: 'Sistema' },
];

/** El panel de quien administra la plataforma. No carga la marca ni las sucursales de ningún gimnasio. */
const PlataformaLayout = () => {
  const navigate = useNavigate();
  // El detalle de un gimnasio es parte de «Gimnasios».
  const { pathname } = useLocation();
  const seccion = SECCIONES.find(({ ruta }) => ruta !== '/plataforma' && pathname.startsWith(ruta)) || (pathname.startsWith(RUTA_CUENTA) ? { ruta: RUTA_CUENTA } : SECCIONES[0]);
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
          {SECCIONES.map(({ ruta, nombre }) => (
            <Link key={ruta} to={ruta} aria-current={seccion.ruta === ruta ? 'page' : undefined}>{nombre}</Link>
          ))}
        </nav>
        <div className="pf-cuenta">
          <Link to={RUTA_CUENTA} aria-current={seccion.ruta === RUTA_CUENTA ? 'page' : undefined} className="pf-enlace" title={correo}>Mi cuenta</Link>
          <button type="button" onClick={cerrarSesion} className="pf-boton pf-boton-chico"><LogOut size={16} aria-hidden="true" /> Cerrar sesión</button>
        </div>
      </header>
      <main id="contenido-plataforma" tabIndex={-1} className="pf-contenido"><Outlet /></main>
      <ControlSesion rutaLogin={RUTA_ACCESO} />
    </div>
  );
};

export default PlataformaLayout;
