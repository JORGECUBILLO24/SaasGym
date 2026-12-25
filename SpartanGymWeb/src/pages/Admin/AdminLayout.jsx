import { useEffect, useRef, useState } from 'react';
import { Link, Outlet, NavLink, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, Users, CreditCard,
  BarChart3, Settings, Bell, ShoppingCart,
  Menu, X, UserCircle, LogOut, Dumbbell,
  PanelLeftClose, PanelLeftOpen, History, IdCard, QrCode, Wallet, CalendarDays, MessageCircle,
} from 'lucide-react';

import AvisoSuscripcion from '../../components/AvisoSuscripcion';
import ControlSesion from '../../components/ControlSesion';
import Avatar from '../../components/Avatar';
import SelectorSucursal from '../../components/SelectorSucursal';
import {
  cerrarSesionActual,
  EVENTO_CUENTA_ACTUAL,
  guardarCuentaActual,
  leerCuentaActual,
} from '../../utils/cuentaActual';
import { useLogosApp } from '../../utils/logosApp';
import { SucursalProvider, useSucursalGlobal } from '../../context/SucursalContext';
import { ModulosProvider, SIN_PUESTO, useIncluye, usePermisos } from '../../context/ModulosContext';
import { cerrarSesionServidor, operacionApi } from '../../services/api';
import { obtenerNombreGimnasio, useConfiguracionApp } from '../../utils/configuracionApp';

// El menú lateral. Lo que se hace de vez en cuando se abre desde dentro: registrar a un socio, en
// Socios; sucursales, horario y rachas, en Configuración.
const OPCIONES_MENU = [
  { to: '/admin', etiqueta: 'Inicio', icono: LayoutDashboard, exact: true },
  { to: '/admin/socios', etiqueta: 'Socios', icono: IdCard },
  { to: '/admin/seguimiento', etiqueta: 'Seguimiento', icono: MessageCircle },
  { to: '/admin/membresias', etiqueta: 'Membresías', icono: CreditCard },
  { to: '/admin/check-in', etiqueta: 'Entrada QR', icono: QrCode, permiso: 'ENTRADAS' },
  { to: '/admin/clases', etiqueta: 'Clases', icono: CalendarDays },
  { to: '/admin/rutinas', etiqueta: 'Rutinas', icono: Dumbbell, modulo: 'RUTINAS', permiso: 'RUTINAS' },
  { to: '/admin/usuarios', etiqueta: 'Personal', icono: Users, permiso: SIN_PUESTO },
  { to: '/admin/tienda', etiqueta: 'Tienda', icono: ShoppingCart, modulo: 'TIENDA', permiso: ['TIENDA', 'INVENTARIO'] },
  { to: '/admin/caja', etiqueta: 'Cierre de caja', icono: Wallet, permiso: 'CAJA' },
  { to: '/admin/finanzas', tambien: '/admin/reportes', etiqueta: 'Finanzas y reportes', icono: BarChart3 },
  { to: '/admin/mensajes', etiqueta: 'Mensajes', icono: Bell, permiso: 'MENSAJES' },
  { to: '/admin/configuracion', etiqueta: 'Configuración', icono: Settings, permiso: 'CONFIGURACION' },
];

/** Lo que traen el plan y el puesto. Finanzas y Reportes comparten opción: si hay una sola, la opción es esa. */
const opcionesVisibles = (incluye, puede) => OPCIONES_MENU.flatMap((opcion) => {
  // El historial vive en Personal: quien solo ve el historial entra directo a él.
  if (opcion.to === '/admin/usuarios' && !puede(SIN_PUESTO) && puede('HISTORIAL')) {
    return [{ ...opcion, to: '/admin/usuarios/historial', etiqueta: 'Historial', icono: History, permiso: undefined }];
  }
  if (opcion.to !== '/admin/finanzas') return incluye(opcion.modulo) && puede(opcion.permiso) ? [opcion] : [];
  const finanzas = incluye('FINANZAS') && puede('FINANZAS');
  const reportes = incluye('REPORTES') && puede('REPORTES');
  if (finanzas && reportes) return [opcion];
  if (finanzas) return [{ ...opcion, tambien: undefined, etiqueta: 'Finanzas' }];
  return reportes ? [{ ...opcion, to: '/admin/reportes', tambien: undefined, etiqueta: 'Reportes' }] : [];
});

/** Donde la sucursal elegida cambia las cifras. En las demás pantallas no hace nada, así que no se ofrece. */
const PAGINAS_POR_SUCURSAL = ['/admin', '/admin/finanzas', '/admin/reportes'];

/** La página abierta. Al cambiar de sucursal se vuelve a montar, para pedir las cifras de la nueva. */
const PaginaAbierta = ({ ruta }) => {
  const { sucursalActivaId } = useSucursalGlobal();
  const porSucursal = PAGINAS_POR_SUCURSAL.includes(ruta);
  return (
    <div key={porSucursal ? `${ruta} ${sucursalActivaId}` : ruta} className="page-transition-shell sp-workspace-content">
      <Outlet context={{ unaSucursal: porSucursal && Boolean(sucursalActivaId) }} />
    </div>
  );
};

const OpcionesMenu = ({ compacto }) => {
  const incluye = useIncluye();
  const { puede } = usePermisos();
  return opcionesVisibles(incluye, puede).map((opcion) => <ElementoNavegacion key={opcion.to} compacto={compacto} {...opcion} />);
};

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
      case '/admin': return 'Inicio';
      case '/admin/usuarios': return 'Personal';
      case '/admin/usuarios/puestos': return 'Personal · Puestos';
      case '/admin/usuarios/historial': return 'Personal · Historial';
      case '/admin/check-in': return 'Entrada QR';
      case '/admin/caja': return 'Cierre de caja';
      case '/admin/finanzas': return 'Finanzas';
      case '/admin/tienda/inventario': return 'Tienda · Inventario';
      case '/admin/tienda/ventas': return 'Tienda · Ventas';
      case '/admin/tienda/pedidos': return 'Tienda · Pedidos';
      case '/admin/reportes': return 'Reportes';
      case '/admin/configuracion': return 'Configuración';
      case '/admin/configuracion/facturacion': return 'Configuración · Facturación';
      case '/admin/configuracion/conexiones': return 'Configuración · Conexiones';
      case '/admin/configuracion/plan': return 'Configuración · Mi plan';
      case '/admin/configuracion/mi-pagina': return 'Configuración · Mi página';
      case '/admin/configuracion/sucursales': return 'Configuración · Sucursales';
      case '/admin/membresias': return 'Membresías';
      case '/admin/membresias/planes': return 'Membresías · Planes';
      case '/admin/membresias/renovaciones': return 'Membresías · Renovaciones';
      case '/admin/membresias/transferencias': return 'Membresías · Transferencias';
      case '/admin/configuracion/rachas': return 'Configuración · Rachas';
      case '/admin/configuracion/horario': return 'Configuración · Horario';
      case '/admin/socios/registrar': return 'Socios · Registrar';
      case '/admin/socios': return 'Socios';
      case '/admin/mensajes': return 'Mensajes';
      case '/admin/perfil': return 'Mi perfil';
      case '/admin/rutinas': return 'Rutinas';
      default: return 'Administración';
    }
  };

  return (
    <SucursalProvider>
      <ModulosProvider>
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
          <Link to="/admin" aria-label={`${nombreGimnasio}: ir al inicio`} className="inline-flex max-w-full">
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
          aria-label="Principal"
          className={`custom-scrollbar flex-1 space-y-1 overflow-y-auto px-4 py-2 ${menuCompacto ? 'lg:px-2' : ''}`}
          onClick={(event) => {
            if (event.target.closest('a')) setMenuAbierto(false);
          }}
        >
          <OpcionesMenu compacto={menuCompacto} />

          <div className="mt-4 border-t border-white/5 pt-4">
            <BotonCerrarSesion compacto={menuCompacto} onClick={cerrarSesion} />
          </div>
        </nav>
      </aside>

      <div className="flex min-h-dvh min-w-0 flex-1 flex-col overflow-hidden">
        <header className="admin-header z-30 flex min-h-16 flex-wrap items-center justify-between gap-3 border-b border-white/5 bg-[#050505]/80 px-3 py-3 backdrop-blur-md sm:min-h-20 sm:px-6 lg:px-8">
          <div className="flex min-w-0 flex-1 items-center gap-3 sm:gap-4">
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
            <h1 className="min-w-0 truncate text-[15px] font-bold tracking-tight sm:text-lg">{obtenerTituloPagina()}</h1>
          </div>

          {PAGINAS_POR_SUCURSAL.includes(ubicacionActual.pathname) && (
            <SelectorSucursal className="order-last flex w-full md:order-none md:ml-auto md:w-auto" />
          )}
          <div className="flex shrink-0 items-center gap-3 sm:gap-4">
            <Link to="/admin/mensajes" aria-label="Ver mensajes" className="rounded-lg p-2 text-gray-400 transition-all hover:bg-white/5 hover:text-white">
              <Bell size={20} />
            </Link>
            <MenuCuenta cuenta={cuentaActual} onCerrarSesion={cerrarSesion} />
          </div>
        </header>
        <AvisoSuscripcion />

        <main id="contenido-admin" tabIndex={-1} className="admin-main min-w-0 flex-1 overflow-y-auto bg-[#050505]">
          <PaginaAbierta ruta={ubicacionActual.pathname} />
        </main>
      </div>
      <ControlSesion />
      </div>
      </ModulosProvider>
    </SucursalProvider>
  );
};

// `tambien`: otra dirección de la misma sección. Estando en ella, el enlace la usa para quedar marcado.
const ElementoNavegacion = ({ icono: Icono, etiqueta, to, tambien, exact, compacto }) => (
  <NavLink
    to={useLocation().pathname === tambien ? tambien : to}
    end={exact}
    aria-label={etiqueta}
    title={compacto ? etiqueta : undefined}
    className={({ isActive }) => `flex w-full items-center gap-3 rounded-xl p-3 text-sm font-medium transition-colors duration-150 ${compacto ? 'lg:justify-center lg:px-0' : ''} ${isActive ? 'bg-red-600 text-white shadow-lg shadow-red-900/40' : 'text-gray-400 hover:bg-white/5 hover:text-white'}`}
  >
    <Icono size={18} aria-hidden="true" /> <span className={compacto ? 'lg:sr-only' : ''}>{etiqueta}</span>
  </NavLink>
);

// Menú del avatar: lo personal de la cuenta (perfil y salir).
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
