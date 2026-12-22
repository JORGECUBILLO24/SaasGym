import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { Building2, LogOut, Plus } from 'lucide-react';
import ControlSesion from '../../components/ControlSesion';
import { authStorage, cerrarSesionServidor } from '../../services/api';
import { cerrarSesionActual } from '../../utils/cuentaActual';
import { ROL_PLATAFORMA, rutaAcceso } from '../../utils/rutasPorRol';
import { COLORES_PLATAFORMA } from './coloresPlataforma';

const RUTA_ACCESO = rutaAcceso(ROL_PLATAFORMA);

const enlaceMenu = ({ isActive }) => `inline-flex items-center gap-2 rounded-xl px-3 py-2.5 text-sm font-medium transition-colors duration-150 ${isActive ? 'bg-red-600 text-white' : 'text-gray-400 hover:bg-white/5 hover:text-white'}`;

/** El panel de quien administra la plataforma. No carga la marca ni las sucursales de ningún gimnasio. */
const PlataformaLayout = () => {
  const navigate = useNavigate();
  const correo = authStorage.getUser()?.email;

  const cerrarSesion = () => {
    cerrarSesionServidor();
    cerrarSesionActual('manual');
    navigate(RUTA_ACCESO, { replace: true });
  };

  return (
    <div style={COLORES_PLATAFORMA} className="admin-theme flex min-h-dvh flex-col bg-[#050505] font-sans text-white">
      <a href="#contenido-plataforma" className="skip-navigation">Saltar al contenido</a>
      <header className="admin-header border-b border-white/5 bg-[#050505] px-4 py-3 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
          <div className="min-w-0">
            <p className="text-base font-black tracking-tight text-white">Plataforma SaasGym</p>
            {correo && <p className="truncate text-xs text-gray-400">{correo}</p>}
          </div>
          <button
            type="button"
            onClick={cerrarSesion}
            className="inline-flex items-center gap-2 rounded-xl px-3 py-2.5 text-sm font-medium text-gray-400 transition-colors hover:bg-white/5 hover:text-white lg:order-last"
          >
            <LogOut size={18} /> Cerrar sesión
          </button>
          <nav aria-label="Plataforma" className="flex w-full flex-wrap gap-1 lg:ml-auto lg:w-auto">
            <NavLink to="/plataforma" end className={enlaceMenu}><Building2 size={18} /> Gimnasios</NavLink>
            <NavLink to="/plataforma/registrar" className={enlaceMenu}><Plus size={18} /> Registrar gimnasio</NavLink>
          </nav>
        </div>
      </header>
      <main id="contenido-plataforma" tabIndex={-1} className="admin-main min-w-0 flex-1 bg-[#050505]">
        <div className="sp-workspace-content"><Outlet /></div>
      </main>
      <ControlSesion rutaLogin={RUTA_ACCESO} />
    </div>
  );
};

export default PlataformaLayout;
