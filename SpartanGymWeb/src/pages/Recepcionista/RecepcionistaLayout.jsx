import { useEffect, useState } from 'react';
import { Outlet, NavLink, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, CreditCard, Bell,
  UserPlus, Menu, X, QrCode, ClipboardList, User, LogOut, ShoppingCart, IdCard, Wallet, CalendarDays, MessageCircle
} from 'lucide-react';

import ControlSesion from '../../components/ControlSesion';
import { cerrarSesionActual } from '../../utils/cuentaActual';
import { ModulosProvider, useIncluye, usePermisos } from '../../context/ModulosContext';
import { cerrarSesionServidor, operacionApi } from '../../services/api';
import { useLogosApp } from '../../utils/logosApp';
import { obtenerNombreGimnasio, useConfiguracionApp } from '../../utils/configuracionApp';
import { plural } from '../../utils/textos';

const RecepcionistaLayout = () => {
  const [menuAbierto, setMenuAbierto] = useState(false);
  const [notificacionesSinLeer, setNotificacionesSinLeer] = useState(0);
  const ubicacionActual = useLocation();
  const navigate = useNavigate();
  const logos = useLogosApp();
  const configuracion = useConfiguracionApp();
  const nombreGimnasio = obtenerNombreGimnasio(configuracion);
  const mostrarLogoPrincipal = Boolean(logos.principal);

  useEffect(() => {
    let activo = true;
    const actualizarContador = () => {
      operacionApi.notificaciones()
        .then((notificaciones) => {
          if (activo) {
            setNotificacionesSinLeer(notificaciones.filter((notificacion) => !notificacion.leida).length);
          }
        })
        .catch((error) => {
          console.error('Error al actualizar el contador de notificaciones:', error);
        });
    };

    actualizarContador();
    const intervalo = window.setInterval(actualizarContador, 60_000);
    return () => {
      activo = false;
      window.clearInterval(intervalo);
    };
  }, []);

  const cerrarSesion = () => {
    cerrarSesionServidor();
    cerrarSesionActual('manual');
    setMenuAbierto(false);
    navigate('/login', { replace: true });
  };

  const obtenerTituloPagina = () => {
    switch (ubicacionActual.pathname) {
      case '/recepcion': return 'Panel de inicio';
      case '/recepcion/caja': return 'Cierre de caja';
      case '/recepcion/check-in': return 'Check-in de Socios';
      case '/recepcion/registrar-socio': return 'Registrar Nuevo Socio';
      case '/recepcion/socios': return 'Ficha del socio';
      case '/recepcion/pagos': return 'Membresías · Renovaciones';
      case '/recepcion/ventas': return 'Tienda · Ventas';
      case '/recepcion/tienda/ventas': return 'Tienda · Ventas';
      case '/recepcion/tienda/pedidos': return 'Tienda · Pedidos';
      case '/recepcion/membresias': return 'Membresías';
      case '/recepcion/membresias/planes': return 'Membresías · Planes';
      case '/recepcion/membresias/renovaciones': return 'Membresías · Renovaciones';
      case '/recepcion/membresias/transferencias': return 'Membresías · Transferencias';
      case '/recepcion/asistencias': return 'Control de Asistencias';
      case '/recepcion/notificaciones': return 'Notificaciones';
      case '/recepcion/perfil': return 'Mi Perfil';
      default: return 'Panel de recepcionista';
    }
  };

  return (
    <ModulosProvider>
    <div className="reception-theme flex min-h-dvh overflow-hidden bg-[#050505] font-sans text-white transition-colors duration-300">
      <a href="#contenido-recepcion" className="skip-navigation">Saltar al contenido</a>
      {menuAbierto && (
        <div
          className="fixed inset-0 z-40 bg-black/60 backdrop-blur-sm transition-opacity duration-300 lg:hidden"
          onClick={() => setMenuAbierto(false)}
        />
      )}

      <aside id="menu-recepcion" className={`reception-sidebar fixed inset-y-0 left-0 z-50 flex w-[min(18rem,calc(100vw-1.25rem))] flex-col border-r border-white/5 bg-[#0a0a0a] shadow-2xl shadow-black/50 transition-transform duration-300 lg:static lg:w-72 lg:translate-x-0 ${menuAbierto ? 'visible translate-x-0' : 'invisible -translate-x-full lg:visible'}`}>
        <div className="flex shrink-0 items-center justify-between px-5 py-4 sm:py-5">
          <NavLink to="/recepcion" aria-label={`${nombreGimnasio}: ir al inicio`} className="inline-flex max-w-full">
            {mostrarLogoPrincipal ? (
              <img src={logos.principal} alt={nombreGimnasio} width="320" height="213" decoding="async" className="h-auto w-44 max-w-full object-contain drop-shadow-[0_0_14px_rgba(220,38,38,0.45)] transition duration-300 hover:scale-[1.02]" />
            ) : <span className="max-w-44 text-center text-base font-black uppercase tracking-wide text-white">{nombreGimnasio}</span>}
          </NavLink>
          <button
            onClick={() => setMenuAbierto(false)}
            className="rounded-lg p-2 text-white transition-colors hover:bg-white/10 lg:hidden"
            aria-label="Cerrar menú"
          >
            <X size={24} />
          </button>
        </div>

        <nav
          className="custom-scrollbar flex-1 space-y-1 overflow-y-auto px-4 py-2"
          onClick={(event) => {
            if (event.target.closest('a')) setMenuAbierto(false);
          }}
        >
          <ElementoNavegacion to="/recepcion" icono={<LayoutDashboard size={18} />} etiqueta="Inicio" exact />
          <SiPuede permiso="ENTRADAS"><ElementoNavegacion to="/recepcion/check-in" icono={<QrCode size={18} />} etiqueta="Check-in" /></SiPuede>
          <ElementoNavegacion to="/recepcion/registrar-socio" icono={<UserPlus size={18} />} etiqueta="Registrar socio" />
          <ElementoNavegacion to="/recepcion/socios" icono={<IdCard size={18} />} etiqueta="Fichas de socios" />
          <ElementoNavegacion to="/recepcion/seguimiento" icono={<MessageCircle size={18} />} etiqueta="Seguimiento" />
          <ElementoNavegacion to="/recepcion/clases" icono={<CalendarDays size={18} />} etiqueta="Clases" />
          <ElementoNavegacion to="/recepcion/membresias" icono={<CreditCard size={18} />} etiqueta="Membresías" />
          <SiPuede permiso="TIENDA"><EnlaceTienda /></SiPuede>
          <SiPuede permiso="CAJA"><ElementoNavegacion to="/recepcion/caja" icono={<Wallet size={18} />} etiqueta="Cierre de caja" /></SiPuede>
          <ElementoNavegacion to="/recepcion/asistencias" icono={<ClipboardList size={18} />} etiqueta="Asistencias" />
          <ElementoNavegacion
            to="/recepcion/notificaciones"
            icono={<Bell size={18} />}
            etiqueta="Notificaciones"
            contadorNoLeidas={notificacionesSinLeer}
          />
          <ElementoNavegacion to="/recepcion/perfil" icono={<User size={18} />} etiqueta="Perfil" />

          <div className="mt-4 border-t border-white/5 pt-4">
            <BotonCerrarSesion onClick={cerrarSesion} />
          </div>
        </nav>
      </aside>

      <div className="reception-main flex min-h-dvh min-w-0 flex-1 flex-col overflow-hidden bg-[#0a0a0a]">
        <header className="reception-header flex min-h-16 shrink-0 items-center justify-between gap-3 border-b border-white/5 bg-[#0a0a0a]/90 px-3 py-3 backdrop-blur-md sm:px-5 lg:px-8">
          <div className="flex min-w-0 items-center gap-3 sm:gap-4">
            <button
              onClick={() => setMenuAbierto(true)}
              className="shrink-0 rounded-lg p-2 transition-colors hover:bg-white/10 lg:hidden"
              aria-label="Abrir menú"
              aria-expanded={menuAbierto}
              aria-controls="menu-recepcion"
            >
              <Menu size={24} />
            </button>
            <h1 className="min-w-0 truncate text-[15px] font-semibold text-gray-200 sm:text-base">{obtenerTituloPagina()}</h1>
          </div>

          <div className="flex shrink-0 items-center gap-3 sm:gap-5">
            <SiPuede permiso="ENTRADAS"><NavLink to="/recepcion/check-in" className="hidden items-center gap-2 rounded-lg border border-white/10 px-3 py-2 text-sm text-gray-200 transition-colors hover:bg-white/5 md:inline-flex">
              <QrCode size={16} /> Registrar asistencia
            </NavLink></SiPuede>
            <NavLink to="/recepcion/notificaciones" aria-label="Ver notificaciones" className="flex h-11 w-11 items-center justify-center rounded-lg text-gray-400 transition-colors hover:bg-white/5 hover:text-white">
              <Bell size={20} />
            </NavLink>

            <NavLink to="/recepcion/perfil" aria-label="Recepcionista: mi perfil" className="flex cursor-pointer items-center gap-3 transition-opacity hover:opacity-90 lg:border-l lg:border-white/10 lg:pl-5">
              <div className="rounded-full bg-[#2a0808] p-2 text-red-500">
                <User size={18} />
              </div>
              <div className="hidden md:block">
                <p className="text-sm font-medium text-white">Recepcionista</p>
              </div>
            </NavLink>
          </div>
        </header>

        <main id="contenido-recepcion" tabIndex={-1} className="min-w-0 flex-1 overflow-y-auto">
          <div key={ubicacionActual.pathname} className="page-transition-shell sp-workspace-content">
            <Outlet />
          </div>
        </main>
      </div>
      <ControlSesion />
    </div>
    </ModulosProvider>
  );
};

/** Lo que el puesto de la persona no incluye no se enseña. */
const SiPuede = ({ permiso, children }) => (usePermisos().puede(permiso) ? children : null);

const EnlaceTienda = () => (
  useIncluye()('TIENDA') && <ElementoNavegacion to="/recepcion/tienda" icono={<ShoppingCart size={18} />} etiqueta="Tienda" />
);

const ElementoNavegacion = ({ icono, etiqueta, to, exact, contadorNoLeidas = 0 }) => (
  <NavLink
    to={to}
    end={exact}
    className={({ isActive }) =>
      `flex w-full items-center gap-3 rounded-lg p-2.5 text-sm transition-colors duration-150 ${
        isActive
          ? 'bg-red-600 font-medium text-white'
          : 'text-gray-400 hover:bg-white/5 hover:text-white'
      }`
    }
  >
    {icono} <span>{etiqueta}</span>
    {contadorNoLeidas > 0 && (
      <span
        aria-label={plural(contadorNoLeidas, 'notificación sin leer', 'notificaciones sin leer')}
        className="ml-auto shrink-0 rounded-full bg-red-600 px-1.5 py-0.5 text-center text-xs font-bold leading-none text-white"
      >
        {contadorNoLeidas > 99 ? '99+' : contadorNoLeidas}
      </span>
    )}
  </NavLink>
);

const BotonCerrarSesion = ({ onClick }) => (
  <button
    type="button"
    onClick={onClick}
    className="group flex w-full items-center gap-3 rounded-lg p-2.5 text-sm font-bold text-red-500 transition-colors duration-150 hover:bg-red-500/10"
  >
    <span className="rounded-lg p-1.5 transition-colors group-hover:bg-red-500/10">
      <LogOut size={18} />
    </span>
    <span>Cerrar sesión</span>
  </button>
);

export default RecepcionistaLayout;
