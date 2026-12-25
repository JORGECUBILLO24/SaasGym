import { lazy, Suspense, useEffect, useState } from 'react';
import { BrowserRouter as Router, Navigate, Route, Routes, useLocation, useParams, useSearchParams } from 'react-router-dom';
import Portada from './pages/Producto/Portada.jsx';
import RequiereModulo from './components/RequiereModulo';
import { authStorage } from './services/api';
import { ROL_PLATAFORMA, rutaInicio } from './utils/rutasPorRol';
import { obtenerNombreGimnasio, sincronizarConfiguracionRemota, useConfiguracionApp } from './utils/configuracionApp';
import { LEGALES_ACTIVAS, NOMBRE_PRODUCTO, esPaginaDeGimnasio, esPaginaDelProducto } from './utils/marcaProducto';

const Login = lazy(() => import('./pages/Login.jsx'));
const Registro = lazy(() => import('./pages/Registro.jsx'));
const RestablecerContrasena = lazy(() => import('./pages/RestablecerContrasena.jsx'));
const CambiarContrasena = lazy(() => import('./pages/CambiarContrasena.jsx'));
const PaginaGimnasio = lazy(() => import('./pages/Gimnasio/PaginaGimnasio.jsx'));
const PortadaGimnasio = lazy(() => import('./pages/Gimnasio/PortadaGimnasio.jsx'));
const Privacidad = lazy(() => import('./pages/Producto/Legales.jsx').then((m) => ({ default: m.Privacidad })));
const Terminos = lazy(() => import('./pages/Producto/Legales.jsx').then((m) => ({ default: m.Terminos })));
const Cookies = lazy(() => import('./pages/Producto/Legales.jsx').then((m) => ({ default: m.Cookies })));

const Reembolsos = lazy(() => import('./pages/Producto/Reembolsos.jsx'));

const AdminLayout = lazy(() => import('./pages/Admin/AdminLayout.jsx'));
const InicioAdmin = lazy(() => import('./pages/Admin/sub_pages/Inicio.jsx'));
const InicioSegunPuesto = lazy(() => import('./pages/Admin/sub_pages/InicioSegunPuesto.jsx'));
const PersonalUnificado = lazy(() => import('./pages/Admin/sub_pages/PersonalUnificado.jsx'));
const Usuarios = lazy(() => import('./pages/Admin/sub_pages/Usuarios.jsx'));
const Puestos = lazy(() => import('./pages/Admin/sub_pages/Puestos.jsx'));
const Historial = lazy(() => import('./pages/Admin/sub_pages/Historial.jsx'));
const Facturacion = lazy(() => import('./pages/Admin/sub_pages/Facturacion.jsx'));
const Conexiones = lazy(() => import('./pages/Admin/sub_pages/Conexiones.jsx'));
const Rutinas = lazy(() => import('./pages/Admin/sub_pages/Rutinas.jsx'));
const Finanzas = lazy(() => import('./pages/Admin/sub_pages/Finanzas.jsx'));
const Inventario = lazy(() => import('./pages/Admin/sub_pages/Inventario.jsx'));
const VentaProductosAdmin = lazy(() => import('./pages/Admin/sub_pages/VentaProductos.jsx'));
const Reportes = lazy(() => import('./pages/Admin/sub_pages/Reportes.jsx'));
const Sucursales = lazy(() => import('./pages/Admin/sub_pages/Sucursales.jsx'));
const MembresiasAdmin = lazy(() => import('./pages/Admin/sub_pages/Membresias.jsx'));
const RachasAdmin = lazy(() => import('./pages/Admin/sub_pages/Rachas.jsx'));
const HorarioAdmin = lazy(() => import('./pages/Admin/sub_pages/Horario.jsx'));
const MiPagina = lazy(() => import('./pages/Admin/sub_pages/MiPagina.jsx'));
const MiPlan = lazy(() => import('./pages/Admin/sub_pages/MiPlan.jsx'));
const Configuracion = lazy(() => import('./pages/Admin/sub_pages/Configuracion.jsx'));
const SocioAdm = lazy(() => import('./pages/Admin/sub_pages/Socioadm.jsx'));
const MensajesGlobales = lazy(() => import('./pages/Admin/sub_pages/MensajesGlobales.jsx'));
const SociosAdmin = lazy(() => import('./pages/Admin/sub_pages/Socios.jsx'));
const ImportarSocios = lazy(() => import('./pages/Admin/sub_pages/ImportarSocios.jsx'));
const Seguimiento = lazy(() => import('./pages/Seguimiento.jsx'));
const Clases = lazy(() => import('./pages/Clases.jsx'));
const ConfiguracionUnificadaAdmin = lazy(() => import('./pages/Admin/sub_pages/ConfiguracionUnificada.jsx'));
const PerfilAdmin = lazy(() => import('./pages/Admin/sub_pages/PerfilAdmin.jsx'));

const PlataformaLayout = lazy(() => import('./pages/Plataforma/PlataformaLayout.jsx'));
const AccesoPlataforma = lazy(() => import('./pages/Plataforma/AccesoPlataforma.jsx'));
const GimnasiosPlataforma = lazy(() => import('./pages/Plataforma/GimnasiosPlataforma.jsx'));
const DetalleGimnasio = lazy(() => import('./pages/Plataforma/DetalleGimnasio.jsx'));
const PlanesPlataforma = lazy(() => import('./pages/Plataforma/PlanesPlataforma.jsx'));
const PromocionesPlataforma = lazy(() => import('./pages/Plataforma/PromocionesPlataforma.jsx'));
const PaginaPrincipal = lazy(() => import('./pages/Plataforma/PaginaPrincipal.jsx'));
const Sistema = lazy(() => import('./pages/Plataforma/Sistema.jsx'));
const CuentaPlataforma = lazy(() => import('./pages/Plataforma/CuentaPlataforma.jsx'));
const RegistrarGimnasio = lazy(() => import('./pages/Plataforma/RegistrarGimnasio.jsx'));

const RecepcionistaLayout = lazy(() => import('./pages/Recepcionista/RecepcionistaLayout.jsx'));
const InicioRecepcion = lazy(() => import('./pages/Recepcionista/sub_pages/Inicio.jsx'));
const CheckIn = lazy(() => import('./pages/Recepcionista/sub_pages/CheckIn.jsx'));
const RegistrarSocio = lazy(() => import('./pages/Recepcionista/sub_pages/RegistrarSocio.jsx'));
const Pagos = lazy(() => import('./pages/Recepcionista/sub_pages/Pagos.jsx'));
const VentaProductosRecepcion = lazy(() => import('./pages/Recepcionista/sub_pages/VentaProductos.jsx'));
const MembresiasRecepcion = lazy(() => import('./pages/Recepcionista/sub_pages/Membresia.jsx'));
const Asistencias = lazy(() => import('./pages/Recepcionista/sub_pages/Asistencias.jsx'));
const Notificaciones = lazy(() => import('./pages/Recepcionista/sub_pages/Notificaciones.jsx'));
const Perfil = lazy(() => import('./pages/Recepcionista/sub_pages/Perfil.jsx'));
const FichaSocios = lazy(() => import('./components/FichaSocios.jsx'));
const CierreCaja = lazy(() => import('./pages/CierreCaja.jsx'));
const PantallaAsistencia = lazy(() => import('./pages/PantallaAsistencia/PantallaAsistencia.jsx'));
const FinanzasUnificadaAdmin = lazy(() => import('./pages/Admin/sub_pages/FinanzasUnificada.jsx'));
const MembresiasUnificadasAdmin = lazy(() => import('./pages/Admin/sub_pages/MembresiasUnificadas.jsx'));
const TiendaUnificadaAdmin = lazy(() => import('./pages/Admin/sub_pages/TiendaUnificada.jsx'));
const MembresiasUnificadasRecepcion = lazy(() => import('./pages/Recepcionista/sub_pages/MembresiasUnificadas.jsx'));
const TiendaUnificadaRecepcion = lazy(() => import('./pages/Recepcionista/sub_pages/TiendaUnificada.jsx'));
const PedidosApp = lazy(() => import('./pages/TiendaPedidos.jsx'));
const TransferenciasPendientes = lazy(() => import('./components/TransferenciasPendientes.jsx'));

const NOMBRE_PLATAFORMA = `Plataforma ${NOMBRE_PRODUCTO}`;

/** La plataforma no es de ningún gimnasio: ahí no se carga ni se muestra la marca de uno. */
const useEnPlataforma = () => /^\/plataforma(\/|$)/.test(useLocation().pathname);

/**
 * El título de la página si no es de la sesión de un gimnasio. En /g/… va vacío: lo pone la propia
 * página cuando sabe de qué gimnasio es.
 */
const useTituloPropio = () => {
  const { pathname } = useLocation();
  const enPlataforma = useEnPlataforma();
  if (enPlataforma) return NOMBRE_PLATAFORMA;
  if (esPaginaDelProducto(pathname)) return NOMBRE_PRODUCTO;
  return esPaginaDeGimnasio(pathname) ? '' : null;
};

const PantallaCarga = () => {
  const configuracion = useConfiguracionApp();
  const tituloPropio = useTituloPropio();
  const nombre = tituloPropio ?? obtenerNombreGimnasio(configuracion);

  return (
    <div role="status" aria-live="polite" className="flex min-h-dvh flex-col items-center justify-center gap-4 bg-[#050505] px-4 text-center text-gray-300">
      <span aria-hidden="true" className="loading-indicator" />
      <p className="text-sm font-medium">{nombre ? `Cargando ${nombre}…` : 'Cargando…'}</p>
    </div>
  );
};

const roleMatches = (actualRole, allowedRoles) => {
  if (!allowedRoles?.length) return true;
  return allowedRoles.includes(actualRole);
};

const ProtectedRoute = ({ children, allowedRoles, acceso = '/login' }) => {
  const location = useLocation();
  // La sesión real está en la cookie HttpOnly; si venció, la primera llamada devuelve 401 y
  // apiRequest manda al login. Aquí basta con saber quién inició sesión.
  const user = authStorage.getUser();
  const role = user?.rol?.toUpperCase();

  if (!user) {
    return <Navigate to={acceso} replace state={{ from: location }} />;
  }

  if (!roleMatches(role, allowedRoles)) {
    // Con sesión, cada quien a su panel: el superadmin a la plataforma, el resto al de su gimnasio.
    return <Navigate to={rutaInicio(role)} replace />;
  }

  return children;
};

function RestablecerScroll() {
  const { pathname } = useLocation();
  useEffect(() => {
    // Con #sección, la página baja sola hasta ella.
    if (!window.location.hash) window.scrollTo({ top: 0, left: 0, behavior: 'instant' });
  }, [pathname]);
  return null;
}

const iconoDeLaPestana = () => document.querySelector('link[rel="icon"]');

/** El nombre y el icono de la pestaña y la marca del gimnasio, solo en las páginas que son de ese gimnasio. */
function MarcaDeLaPagina() {
  const configuracion = useConfiguracionApp();
  const nombreGimnasio = obtenerNombreGimnasio(configuracion);
  const tituloPropio = useTituloPropio();
  const usaMarcaGuardada = tituloPropio === null;
  // El icono con que cargó la página: el del gimnasio, si tema-inicial.js lo puso.
  const [iconoAlCargar] = useState(() => iconoDeLaPestana()?.getAttribute('href'));
  const [parametros] = useSearchParams();
  // Quien llega de /g/x a entrar o registrarse ve la marca de x, no la del último gimnasio que abrió.
  // Con una sesión abierta no se cambia: el panel usa esa misma marca.
  const slugDelEnlace = parametros.get('gimnasio') || '';

  useEffect(() => {
    if (usaMarcaGuardada) void sincronizarConfiguracionRemota(authStorage.haySesion() ? '' : slugDelEnlace);
  }, [usaMarcaGuardada, slugDelEnlace]);

  useEffect(() => {
    if (tituloPropio !== '') document.title = tituloPropio ?? nombreGimnasio;
  }, [tituloPropio, nombreGimnasio]);

  useEffect(() => {
    if (iconoAlCargar) iconoDeLaPestana()?.setAttribute('href', usaMarcaGuardada ? iconoAlCargar : '/favicon.svg');
  }, [iconoAlCargar, usaMarcaGuardada]);
  return null;
}

/** Las páginas de beneficios ya no existen: cada dirección lleva a la del gimnasio. */
function BeneficioAnterior() {
  const { slug = authStorage.getGymSlug() } = useParams();
  return <Navigate to={`/g/${slug}`} replace />;
}

/** Sin publicar, las direcciones legales llevan al inicio. */
const legal = (pagina) => (LEGALES_ACTIVAS ? pagina : <Navigate to="/" replace />);

function App() {
  return (
    <Router>
      <RestablecerScroll />
      <MarcaDeLaPagina />
      <div className="app-theme min-h-screen bg-[#050505] font-sans text-white transition-colors duration-300">
        <Suspense fallback={<PantallaCarga />}>
          <Routes>
            <Route path="/" element={<Portada />} />
            <Route path="/privacidad" element={legal(<Privacidad />)} />
            <Route path="/terminos" element={legal(<Terminos />)} />
            <Route path="/cookies" element={legal(<Cookies />)} />
            <Route path="/reembolsos" element={<Reembolsos />} />
            <Route path="/g/:slug" element={<PaginaGimnasio />}>
              <Route index element={<PortadaGimnasio />} />
            </Route>
            <Route path="/g/:slug/beneficios/:beneficio" element={<BeneficioAnterior />} />
            <Route path="/login" element={<Login />} />
            <Route path="/registro" element={<Registro />} />
            <Route path="/restablecer-contrasena" element={<RestablecerContrasena />} />
            <Route path="/cambiar-contrasena" element={<CambiarContrasena />} />
            <Route path="/beneficios/:beneficio" element={<BeneficioAnterior />} />

            <Route
              path="/admin"
              element={(
                <ProtectedRoute allowedRoles={['ROLE_ADMIN']}>
                  <AdminLayout />
                </ProtectedRoute>
              )}
            >
              <Route element={<InicioSegunPuesto />}><Route index element={<InicioAdmin />} /></Route>
              <Route path="usuarios" element={<PersonalUnificado />}>
                <Route index element={<Usuarios />} />
                <Route path="puestos" element={<Puestos />} />
                <Route path="historial" element={<Historial />} />
              </Route>
              <Route element={<RequiereModulo modulo="RUTINAS" />}>
                <Route path="rutinas" element={<Rutinas />} />
              </Route>
              <Route path="inventario" element={<Navigate to="/admin/tienda/inventario" replace />} />
              <Route path="ventas" element={<Navigate to="/admin/tienda/ventas" replace />} />
              <Route element={<FinanzasUnificadaAdmin />}>
                <Route element={<RequiereModulo modulo="FINANZAS" />}>
                  <Route path="finanzas" element={<Finanzas />} />
                </Route>
                <Route element={<RequiereModulo modulo="REPORTES" />}>
                  <Route path="reportes" element={<Reportes />} />
                </Route>
              </Route>
              <Route path="caja" element={<CierreCaja conSucursal />} />
              <Route path="sucursales" element={<Navigate to="/admin/configuracion/sucursales" replace />} />
              <Route path="membresias" element={<MembresiasUnificadasAdmin />}>
                <Route index element={<Navigate to="planes" replace />} />
                <Route path="planes" element={<MembresiasAdmin />} />
                <Route path="renovaciones" element={<Pagos mostrarTransferencias={false} conBuscador conFactura puedeAnular />} />
                <Route path="transferencias" element={<TransferenciasPendientes />} />
              </Route>
              <Route element={<RequiereModulo modulo="TIENDA" />}>
                <Route path="tienda" element={<TiendaUnificadaAdmin />}>
                  <Route index element={<Navigate to="inventario" replace />} />
                  <Route path="inventario" element={<Inventario />} />
                  <Route path="ventas" element={<VentaProductosAdmin />} />
                  <Route path="pedidos" element={<PedidosApp />} />
                </Route>
              </Route>
              <Route path="rachas" element={<Navigate to="/admin/configuracion/rachas" replace />} />
              <Route path="horario" element={<Navigate to="/admin/configuracion/horario" replace />} />
              <Route path="configuracion" element={<ConfiguracionUnificadaAdmin />}>
                <Route index element={<Configuracion />} />
                <Route path="plan" element={<MiPlan />} />
                <Route element={<RequiereModulo modulo="PAGINA" />}>
                  <Route path="mi-pagina" element={<MiPagina />} />
                </Route>
                <Route path="sucursales" element={<Sucursales />} />
                <Route path="horario" element={<HorarioAdmin />} />
                <Route path="rachas" element={<RachasAdmin />} />
                <Route path="facturacion" element={<Facturacion />} />
                <Route path="conexiones" element={<Conexiones />} />
              </Route>
              <Route path="registrar-socio" element={<Navigate to="/admin/socios/registrar" replace />} />
              <Route path="socios" element={<SociosAdmin />} />
              <Route path="socios/registrar" element={<SocioAdm />} />
              <Route path="socios/importar" element={<ImportarSocios />} />
              <Route path="seguimiento" element={<Seguimiento />} />
              <Route path="clases" element={<Clases administra />} />
              <Route path="check-in" element={<CheckIn />} />
              <Route path="mensajes" element={<MensajesGlobales />} />
              <Route path="perfil" element={<PerfilAdmin />} />
            </Route>

            <Route
              path="/recepcion"
              element={(
                <ProtectedRoute allowedRoles={['ROLE_ADMIN', 'ROLE_RECEPCIONISTA']}>
                  <RecepcionistaLayout />
                </ProtectedRoute>
              )}
            >
              <Route index element={<InicioRecepcion />} />
              <Route path="check-in" element={<CheckIn />} />
              <Route path="registrar-socio" element={<RegistrarSocio />} />
              <Route path="socios" element={<FichaSocios />} />
              <Route path="seguimiento" element={<Seguimiento />} />
              <Route path="clases" element={<Clases />} />
              <Route path="pagos" element={<Navigate to="/recepcion/membresias/renovaciones" replace />} />
              <Route path="ventas" element={<Navigate to="/recepcion/tienda/ventas" replace />} />
              <Route path="membresias" element={<MembresiasUnificadasRecepcion />}>
                <Route index element={<Navigate to="planes" replace />} />
                <Route path="planes" element={<MembresiasRecepcion />} />
                <Route path="renovaciones" element={<Pagos mostrarTransferencias={false} conBuscador />} />
                <Route path="transferencias" element={<TransferenciasPendientes />} />
              </Route>
              <Route element={<RequiereModulo modulo="TIENDA" />}>
                <Route path="tienda" element={<TiendaUnificadaRecepcion />}>
                  <Route index element={<Navigate to="ventas" replace />} />
                  <Route path="ventas" element={<VentaProductosRecepcion />} />
                  <Route path="pedidos" element={<PedidosApp />} />
                </Route>
              </Route>
              <Route path="caja" element={<CierreCaja />} />
              <Route path="asistencias" element={<Asistencias />} />
              <Route path="notificaciones" element={<Notificaciones />} />
              <Route path="perfil" element={<Perfil />} />
            </Route>

            <Route path="/plataforma/acceso" element={<AccesoPlataforma />} />
            <Route
              path="/plataforma"
              element={(
                <ProtectedRoute allowedRoles={[ROL_PLATAFORMA]} acceso="/plataforma/acceso">
                  <PlataformaLayout />
                </ProtectedRoute>
              )}
            >
              <Route index element={<GimnasiosPlataforma />} />
              <Route path="gimnasios/:id" element={<DetalleGimnasio />} />
              <Route path="planes" element={<PlanesPlataforma />} />
              <Route path="promociones" element={<PromocionesPlataforma />} />
              <Route path="pagina-principal" element={<PaginaPrincipal />} />
              <Route path="sistema" element={<Sistema />} />
              <Route path="cuenta" element={<CuentaPlataforma />} />
              <Route path="registrar" element={<RegistrarGimnasio />} />
            </Route>

            {/* Segundo monitor de recepción, mirando a la entrada (sin menú) */}
            <Route
              path="/pantalla-asistencia"
              element={(
                <ProtectedRoute allowedRoles={['ROLE_ADMIN', 'ROLE_RECEPCIONISTA']}>
                  <PantallaAsistencia />
                </ProtectedRoute>
              )}
            />

            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </div>
    </Router>
  );
}

export default App;
