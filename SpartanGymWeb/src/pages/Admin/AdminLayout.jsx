import { useEffect, useRef, useState } from 'react';
import { Link, Outlet, NavLink, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, Users, CreditCard, DollarSign, Box,
  BarChart3, Settings, Bell, UserPlus, ShoppingCart,
  Menu, X, Building2, UserCircle, LogOut, Dumbbell,
  PanelLeftClose, PanelLeftOpen, Landmark, IdCard, QrCode, Flame, CalendarClock,
} from 'lucide-react';

import ControlSesion from '../../components/ControlSesion';
import Avatar from '../../components/Avatar';
import {
  cerrarSesionActual,
  EVENTO_CUENTA_ACTUAL,
  guardarCuentaActual,
  leerCuentaActual,
} from '../../utils/cuentaActual';
import { useLogosApp } from '../../utils/logosApp';
import { SucursalProvider } from '../../context/SucursalContext';
import { authStorage, cerrarSesionServidor, operacionApi } from '../../services/api';
import { obtenerNombreGimnasio, useConfiguracionApp } from '../../utils/configuracionApp';

const AdminLayout = () => {
  const [menuAbierto, setMenuAbierto] = useState(false);
  const [menuCompacto, setMenuCompacto] = useState(false);
  const [cuentaActual, setCuentaActual] = useState(() => leerCuentaActual());
  const ubicacionActual = useLocation();
  const navigate = useNavigate();
  const logos = useLogosApp();
  const configuracion = useConfiguracionApp();
  const nombreGimnasio = obtenerNombreGimnasio(configuracion);
  const mostrarLogoPrincipal = Boolean(logos.principal);
  const esSuperAdmin = String(authStorage.getUser()?.rol || '').toUpperCase() === 'ROLE_SUPERADMIN';

  useEffect(() => {
    const actualizarCuenta = () => setCuentaActual(leerCuentaActual());

    window.addEventListener('storage', actualizarCuenta);
    window.addEventListener(EVENTO_CUENTA_ACTUAL, actualizarCuenta);

    return () => {
      window.removeEventListener('storage', actualizarCuenta);
      window.removeEventListener(EVENTO_CUENTA_ACTUAL, actualizarCuenta);
    };
  }, []);

  useEffect(() => {
    operacionApi.perfil()
      .then((datos) => {
        const remota = datos.fotoUrl || '';
        const cuenta = leerCuentaActual();
        if ((cuenta.fotoUrl || '') !== remota) {
          guardarCuentaActual({ ...cuenta, fotoUrl: remota });
        }
      })
      .catch(() => { /* sin sesion API valida: se queda con el valor local */ });
  }, []);

  const cerrarSesion = () => {
    cerrarSesionServidor();
    cerrarSesionActual('manual');
    setMenuAbierto(false);
    navigate('/login', { replace: true });
  };

  const obtenerTituloPagina = () => {
    switch (ubicacionActual.pathname) {
      case '/admin': return 'Panel de administrador';
      case '/admin/usuarios': return 'Personal';
      case '/admin/check-in': return 'Validación QR';
      case '/admin/finanzas': return 'Reportes Financieros';
      case '/admin/inventario': return 'Control de Inventario';
      case '/admin/reportes': return 'Reportes Estadísticos';
      case '/admin/configuracion': return 'Ajustes del Sistema';
      case '/admin/sucursales': return 'Gestión de Sucursales';
      case '/admin/membresias': return 'Gestión de Membresías';
      case '/admin/rachas': return 'Rachas y recompensas';
      case '/admin/horario': return 'Horario del gimnasio';
      case '/admin/registrar-socio': return 'Registro de Socio';
      case '/admin/socios': return 'Ficha del socio';
      case '/admin/mensajes': return 'Mensajes Globales';
      case '/admin/perfil': return 'Perfil del Administrador';
      case '/admin/rutinas': return 'Gestión de Rutinas';
      case '/admin/ventas': return 'Venta de Productos';
      case '/admin/gimnasios': return 'Gimnasios de la plataforma';
      default: return 'Administración';
    }
  };

  return (
    <SucursalProvider>
      <div className="admin-theme flex min-h-dvh overflow-hidden bg-[#050505] font-sans text-white transition-colors duration-300">
      <a href="#contenido-admin" className="skip-navigation">Saltar al contenido</a>
      {menuAbierto && (
        <div
          className="fixed inset-0 z-40 bg-black/60 backdrop-blur-sm transition-opacity duration-300 lg:hidden"
          onClick={() => setMenuAbierto(false)}
        />
      )}

      <aside id="menu-admin" className={`admin-sidebar fixed inset-y-0 left-0 z-50 flex w-[min(18rem,calc(100vw-1.25rem))] flex-col border-r border-white/5 bg-[#050505] shadow-2xl shadow-black/50 transition-[width,transform] duration-300 lg:static lg:flex-none lg:translate-x-0 ${menuCompacto ? 'lg:w-20' : 'lg:w-72'} ${menuAbierto ? 'visible translate-x-0' : 'invisible -translate-x-full lg:visible'}`}>
        <div className={`flex shrink-0 items-center px-5 py-4 sm:py-5 ${menuCompacto ? 'justify-center lg:px-2' : 'justify-between'}`}>
          <Link to="/admin" aria-label="Ir al inicio de administrador" className="inline-flex max-w-full">
            {mostrarLogoPrincipal ? (
              <img src={logos.principal} alt={nombreGimnasio} width="320" height="213" decoding="async" className={`h-auto w-44 max-w-full object-contain drop-shadow-[0_0_14px_rgba(220,38,38,0.45)] transition duration-300 hover:scale-[1.02] ${menuCompacto ? 'lg:hidden' : ''}`} />
            ) : <span className={`max-w-44 text-center text-base font-black uppercase tracking-wide text-white ${menuCompacto ? 'lg:hidden' : ''}`}>{nombreGimnasio}</span>}
          </Link>
          <button
            type="button"
            onClick={() => setMenuCompacto((compacto) => !compacto)}
            className="hidden h-10 w-10 shrink-0 items-center justify-center rounded-lg text-gray-300 transition-colors hover:bg-white/10 hover:text-white lg:inline-flex"
            aria-label={menuCompacto ? 'Expandir menú lateral' : 'Contraer menú lateral'}
            aria-expanded={!menuCompacto}
            aria-controls="menu-admin"
            title={menuCompacto ? 'Expandir menú lateral' : 'Contraer menú lateral'}
          >
            {menuCompacto ? <PanelLeftOpen size={20} /> : <PanelLeftClose size={20} />}
          </button>
          <button
            onClick={() => setMenuAbierto(false)}
            className="rounded-lg p-2 text-white transition-colors hover:bg-white/10 lg:hidden"
            aria-label="Cerrar menú"
          >
            <X size={24} />
          </button>
        </div>

        <nav
          className={`custom-scrollbar flex-1 space-y-1 overflow-y-auto px-4 py-2 ${menuCompacto ? 'lg:px-2' : ''}`}
          onClick={(event) => {
            if (event.target.closest('a')) setMenuAbierto(false);
          }}
        >
          <ElementoNavegacion compacto={menuCompacto} to="/admin" icono={<LayoutDashboard size={18} />} etiqueta="Inicio" exact />

          <GrupoNavegacion compacto={menuCompacto} titulo="Socios" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/registrar-socio" icono={<UserPlus size={18} />} etiqueta="Registrar socio" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/socios" icono={<IdCard size={18} />} etiqueta="Fichas de socios" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/membresias" icono={<CreditCard size={18} />} etiqueta="Membresías" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/rachas" icono={<Flame size={18} />} etiqueta="Rachas" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/check-in" icono={<QrCode size={18} />} etiqueta="Validación QR" />

          <GrupoNavegacion compacto={menuCompacto} titulo="Equipo" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/usuarios" icono={<Users size={18} />} etiqueta="Personal" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/rutinas" icono={<Dumbbell size={18} />} etiqueta="Rutinas" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/sucursales" icono={<Building2 size={18} />} etiqueta="Sucursales" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/horario" icono={<CalendarClock size={18} />} etiqueta="Horario" />

          <GrupoNavegacion compacto={menuCompacto} titulo="Tienda" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/ventas" icono={<ShoppingCart size={18} />} etiqueta="Ventas" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/inventario" icono={<Box size={18} />} etiqueta="Inventario" />

          <GrupoNavegacion compacto={menuCompacto} titulo="Dinero" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/finanzas" icono={<DollarSign size={18} />} etiqueta="Finanzas" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/reportes" icono={<BarChart3 size={18} />} etiqueta="Reportes" />

          <GrupoNavegacion compacto={menuCompacto} titulo="Comunicación" />
          <ElementoNavegacion compacto={menuCompacto} to="/admin/mensajes" icono={<Bell size={18} />} etiqueta="Mensajes" />

          {esSuperAdmin && (
            <>
              <GrupoNavegacion compacto={menuCompacto} titulo="Plataforma" />
              <ElementoNavegacion compacto={menuCompacto} to="/admin/gimnasios" icono={<Landmark size={18} />} etiqueta="Gimnasios" />
            </>
          )}

          <div className="mt-4 border-t border-white/5 pt-4">
            <BotonCerrarSesion compacto={menuCompacto} onClick={cerrarSesion} />
          </div>
        </nav>
      </aside>

      <div className="flex min-h-dvh min-w-0 flex-1 flex-col overflow-hidden">
        <header className="admin-header z-30 flex min-h-16 items-center justify-between gap-3 border-b border-white/5 bg-[#050505]/80 px-3 py-3 backdrop-blur-md sm:min-h-20 sm:px-6 lg:px-8">
          <div className="flex min-w-0 items-center gap-3 sm:gap-4">
            <button
              onClick={() => setMenuAbierto(true)}
              className="shrink-0 rounded-lg p-2 text-white transition-colors hover:bg-white/10 lg:hidden"
              aria-label="Abrir menú"
              aria-expanded={menuAbierto}
              aria-controls="menu-admin"
            >
              <Menu size={22} />
            </button>
            <div className="hidden h-6 w-1 rounded-full bg-red-600 sm:block" />
            <h2 className="min-w-0 truncate text-[15px] font-bold tracking-tight sm:text-lg">{obtenerTituloPagina()}</h2>
          </div>

          <div className="flex shrink-0 items-center gap-3 sm:gap-4">
            <Link to="/admin/mensajes" aria-label="Ver mensajes" className="rounded-lg p-2 text-gray-400 transition-all hover:bg-white/5 hover:text-white">
              <Bell size={20} />
            </Link>
            <MenuCuenta cuenta={cuentaActual} onCerrarSesion={cerrarSesion} />
          </div>
        </header>

        <main id="contenido-admin" tabIndex={-1} className="admin-main min-w-0 flex-1 overflow-y-auto bg-[#050505]">
          <div key={ubicacionActual.pathname} className="page-transition-shell sp-workspace-content">
            <Outlet />
          </div>
        </main>
      </div>
      <ControlSesion />
      </div>
    </SucursalProvider>
  );
};

const ElementoNavegacion = ({ icono, etiqueta, to, exact, compacto }) => (
  <NavLink
    to={to}
    end={exact}
    aria-label={etiqueta}
    title={compacto ? etiqueta : undefined}
    className={({ isActive }) => `flex w-full items-center gap-3 rounded-xl p-3 text-sm font-medium transition-colors duration-150 ${compacto ? 'lg:justify-center lg:px-0' : ''} ${isActive ? 'bg-red-600 text-white shadow-lg shadow-red-900/40' : 'text-gray-400 hover:bg-white/5 hover:text-white'}`}
  >
    {icono} <span className={compacto ? 'lg:sr-only' : ''}>{etiqueta}</span>
  </NavLink>
);

// Título de sección del menú. Con el menú compacto queda una línea divisoria en su lugar.
const GrupoNavegacion = ({ titulo, compacto }) => (
  <div className="px-3 pb-1 pt-5">
    <p className={`text-[10px] font-bold uppercase tracking-widest text-gray-500 ${compacto ? 'lg:sr-only' : ''}`}>{titulo}</p>
    {compacto && <div className="hidden border-t border-white/10 lg:block" aria-hidden="true" />}
  </div>
);

// Menú del avatar: lo personal de la cuenta (perfil, ajustes y salir) fuera del menú lateral.
const MenuCuenta = ({ cuenta, onCerrarSesion }) => {
  const [abierto, setAbierto] = useState(false);
  const contenedor = useRef(null);
  const cerrar = () => setAbierto(false);

  useEffect(() => {
    if (!abierto) return undefined;
    const alClicFuera = (evento) => {
      if (contenedor.current && !contenedor.current.contains(evento.target)) setAbierto(false);
    };
    const alTeclear = (evento) => {
      if (evento.key === 'Escape') setAbierto(false);
    };
    document.addEventListener('mousedown', alClicFuera);
    document.addEventListener('keydown', alTeclear);
    return () => {
      document.removeEventListener('mousedown', alClicFuera);
      document.removeEventListener('keydown', alTeclear);
    };
  }, [abierto]);

  const nombre = cuenta.name || cuenta.username || 'Administrador';
  const opcion = 'flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-gray-300 transition-colors hover:bg-white/5 hover:text-white';

  return (
    <div className="relative" ref={contenedor}>
      <button
        type="button"
        onClick={() => setAbierto((actual) => !actual)}
        className="flex h-9 w-9 items-center justify-center rounded-xl shadow-lg transition duration-300 hover:-translate-y-0.5 hover:scale-105"
        title={nombre}
        aria-label="Menú de la cuenta"
        aria-haspopup="menu"
        aria-expanded={abierto}
      >
        <Avatar fotoUrl={cuenta.fotoUrl} nombre={cuenta.name || cuenta.username} email={cuenta.email} tamano={36} respaldo="AD" />
      </button>
      {abierto && (
        <div role="menu" aria-label="Cuenta" className="absolute right-0 top-12 z-50 w-60 rounded-xl border border-white/10 bg-[#0d0d0d] p-2 shadow-2xl shadow-black/60">
          <div className="border-b border-white/5 px-3 pb-2.5 pt-1.5">
            <p className="truncate text-sm font-bold text-white">{nombre}</p>
            {cuenta.email && <p className="truncate text-xs text-gray-500">{cuenta.email}</p>}
          </div>
          <div className="pt-1.5">
            <Link role="menuitem" to="/admin/perfil" onClick={cerrar} className={opcion}><UserCircle size={16} /> Mi perfil</Link>
            <Link role="menuitem" to="/admin/configuracion" onClick={cerrar} className={opcion}><Settings size={16} /> Configuración</Link>
            <button role="menuitem" type="button" onClick={onCerrarSesion} className={`${opcion} text-red-400 hover:text-red-300`}>
              <LogOut size={16} /> Cerrar sesión
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

const BotonCerrarSesion = ({ onClick, compacto }) => (
  <button
    type="button"
    onClick={onClick}
    aria-label="Cerrar sesión"
    title={compacto ? 'Cerrar sesión' : undefined}
    className={`group flex w-full items-center gap-3 rounded-lg p-2.5 text-sm font-bold text-red-500 transition-colors duration-150 hover:bg-red-500/10 sm:p-3 ${compacto ? 'lg:justify-center lg:px-0' : ''}`}
  >
    <span className="rounded-lg p-1.5 transition-colors group-hover:bg-red-500/10">
      <LogOut size={18} />
    </span>
    <span className={compacto ? 'lg:sr-only' : ''}>Cerrar sesión</span>
  </button>
);

export default AdminLayout;
