import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  Building2,
  Eye,
  EyeOff,
  Lock,
  Mail,
  User,
} from 'lucide-react';
import { guardarCuentaActual, mensajeDelUltimoCierre } from '../utils/cuentaActual';
import { useLogosApp } from '../utils/logosApp';
import { obtenerNombreGimnasio, useConfiguracionApp } from '../utils/configuracionApp';
import { authApi, authStorage, imagenApi } from '../services/api';
import { rutaInicio } from '../utils/rutasPorRol';
import AccesoGoogle from '../components/AccesoGoogle';
import VerificarCorreo from '../components/VerificarCorreo';
import { MENSAJE_ACTIVANDO, esErrorDeArranque, useDespertarApi } from '../utils/despertarApi';

const showcaseImage = imagenApi('gym-youngla-physique.webp');
const clienteGoogle = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim();

// Los roles que entran por aquí. La cuenta de plataforma tiene su propia puerta.
const roleLabels = {
  ROLE_ADMIN: 'Administrador',
  ROLE_RECEPCIONISTA: 'Recepcionista',
};

const SEGUNDOS_ANTES_DE_AVISAR = 6;

const Login = () => {
  const [role, setRole] = useState('');
  // ?gimnasio=slug llega en los enlaces de los correos (credenciales, recuperación): así el código
  // del gimnasio viene precargado y no hay que adivinarlo.
  const [gimnasioSlug, setGimnasioSlug] = useState(() => {
    const desdeEnlace = new URLSearchParams(window.location.search).get('gimnasio')?.trim().toLowerCase();
    return desdeEnlace || authStorage.getGymSlug();
  });
  const slugDelEnlace = new URLSearchParams(window.location.search).get('gimnasio')?.trim().toLowerCase();
  const registro = slugDelEnlace ? `/registro?gimnasio=${encodeURIComponent(slugDelEnlace)}` : '/registro';
  const inicio = slugDelEnlace ? `/g/${encodeURIComponent(slugDelEnlace)}` : '/';
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState(mensajeDelUltimoCierre);
  const [showRecovery, setShowRecovery] = useState(false);
  const [recoveryEmail, setRecoveryEmail] = useState('');
  const [recoveryMessage, setRecoveryMessage] = useState('');
  const [recoveryError, setRecoveryError] = useState('');
  const [recoveryLoading, setRecoveryLoading] = useState(false);
  const [loading, setLoading] = useState(false);
  // La contraseña es correcta pero falta confirmar el correo: se pide el código.
  const [verificandoCorreo, setVerificandoCorreo] = useState(false);
  // La API está en el plan gratuito de Render: tras un rato sin uso se apaga y la primera
  // petición tarda hasta 4 minutos en despertarla. Si el ingreso tarda, se explica por qué.
  const [servidorLento, setServidorLento] = useState(false);
  const navigate = useNavigate();
  // Despierta la API al abrir la página; mientras no responda, el botón queda en espera.
  const { activando, reintentar, disponible: despertarConfigurado } = useDespertarApi();
  // Intentos automáticos que quedan si el login falla porque la API todavía arranca.
  const reintentosLogin = useRef(0);
  const loginPendiente = useRef(false);

  useEffect(() => {
    if (!loading) return undefined;
    const temporizador = window.setTimeout(() => setServidorLento(true), SEGUNDOS_ANTES_DE_AVISAR * 1000);
    return () => {
      window.clearTimeout(temporizador);
      setServidorLento(false);
    };
  }, [loading]);
  const logos = useLogosApp();
  const configuracionApp = useConfiguracionApp();
  const nombreGimnasio = obtenerNombreGimnasio(configuracionApp);
  const logoMarca = logos.acceso || logos.principal;
  const mostrarLogoMarca = Boolean(logoMarca);

  const [rolMalo, setRolMalo] = useState(false);

  const completarSesion = (session) => {
    const apiRole = session.rol?.toUpperCase();
    const selectedRole = role?.toUpperCase();
    if (selectedRole && apiRole !== selectedRole) {
      setError('El rol seleccionado no coincide con el usuario autenticado.');
      setRolMalo(true);
      authStorage.clear();
      return;
    }

    if (!roleLabels[apiRole]) {
      setError('Tu rol no tiene acceso al panel web administrativo.');
      authStorage.clear();
      return;
    }

    const destination = rutaInicio(apiRole);
    authStorage.setSession(session);
    guardarCuentaActual({
      username: session.email || email,
      role: roleLabels[apiRole],
      loggedAt: new Date().toISOString(),
    });
    // Contraseña temporal (la puso administración): primero hay que cambiarla.
    if (session.debeCambiarPassword) {
      navigate('/cambiar-contrasena', { state: { destino: destination } });
      return;
    }
    navigate(destination);
  };

  const handleLogin = async (e) => {
    e?.preventDefault();
    setError('');
    setRolMalo(false);
    setLoading(true);

    try {
      const session = await authApi.login(email.trim(), password, gimnasioSlug);
      completarSesion(session);
    } catch (err) {
      if (err.codigo === 'CORREO_NO_VERIFICADO') {
        setVerificandoCorreo(true);
        return;
      }
      if (despertarConfigurado && esErrorDeArranque(err) && reintentosLogin.current < 3) {
        // La API está arrancando (error de red o 502/503/504 del reenvío): se espera y se reintenta.
        reintentosLogin.current += 1;
        setError('');
        loginPendiente.current = true;
        reintentar();
        return;
      }
      setError(
        err.status
          ? err.message
          : 'No se pudo conectar con la API. Verifica tu conexión a internet.'
      );
    } finally {
      setLoading(false);
    }
  };

  // Cuando la API vuelve a responder, repite el ingreso que se quedó a medias.
  useEffect(() => {
    if (loginPendiente.current && !activando) {
      loginPendiente.current = false;
      handleLogin();
    }
    // handleLogin cambia en cada render; solo importa el momento en que deja de estar activando.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activando]);

  const handleGoogle = async (credential) => {
    setError('');
    setRolMalo(false);
    setLoading(true);
    try {
      const session = await authApi.loginGoogle(credential, gimnasioSlug);
      completarSesion(session);
    } catch (err) {
      setError(err.message || 'No se pudo iniciar sesión con Google.');
    } finally {
      setLoading(false);
    }
  };

  const handleRecovery = async (e) => {
    e.preventDefault();
    setRecoveryMessage('');
    setRecoveryError('');

    const correoDestino = email.trim() || recoveryEmail.trim();
    if (!correoDestino) {
      setRecoveryError('Ingresa tu correo electrónico para enviar el enlace de recuperación.');
      return;
    }

    try {
      setRecoveryLoading(true);
      await authApi.solicitarRestablecimiento(correoDestino, gimnasioSlug);
      setRecoveryMessage('Hemos enviado un correo con las instrucciones de recuperación.');
    } catch (err) {
      setRecoveryError(err.message || 'No se pudo solicitar el enlace de recuperación.');
    } finally {
      setRecoveryLoading(false);
    }
  };

  const usaCorreoIngresado = email.trim().length > 0;

  return (
    <main className="min-h-screen w-full bg-[#070606] text-white flex flex-col lg:grid lg:grid-cols-2 overflow-x-hidden">
      <div className="w-full flex flex-col justify-between p-6 sm:p-8 lg:p-10 xl:p-12 min-h-screen z-10">
        <header className="flex items-center justify-between gap-4">
          <Link
            to={inicio}
            className="inline-flex items-center gap-2 text-xs font-semibold text-neutral-400 hover:text-white transition-colors px-3 py-1.5 rounded-full border border-white/10 hover:border-white/25 bg-white/[0.03]"
            aria-label="Volver al inicio"
          >
            <span>← Volver al inicio</span>
          </Link>
        </header>

        <div className="w-full max-w-md mx-auto my-auto py-4">
          <div className="flex flex-col items-center text-center mb-5">
            <Link to={inicio} className="group inline-block" aria-label={nombreGimnasio}>
              <div className="relative inline-flex items-center justify-center">
                {mostrarLogoMarca ? (
                  <img src={logoMarca} alt={nombreGimnasio} width="180" height="90" className="relative h-20 sm:h-24 w-auto object-contain" />
                ) : <span className="relative max-w-[18rem] text-center text-2xl font-black uppercase tracking-wide text-white sm:text-3xl">{nombreGimnasio}</span>}
              </div>
            </Link>

            <h1 className="mt-3 text-2xl sm:text-3xl font-black uppercase tracking-tight text-white">
              Iniciar Sesión<span>.</span>
            </h1>
            <p className="mt-1 text-xs sm:text-sm text-neutral-400">
              Ingresa tus credenciales para acceder a {nombreGimnasio}
            </p>
          </div>

          <div className="flex p-1 rounded-full bg-white/[0.06] border border-white/10 mb-5">
            <span className="flex-1 text-center py-2 text-xs font-bold rounded-full bg-white text-black shadow-lg">
              Iniciar sesión
            </span>
            <Link
              to={registro}
              className="flex-1 text-center py-2 text-xs font-semibold rounded-full text-neutral-400 hover:text-white transition-colors"
            >
              Crear cuenta
            </Link>
          </div>

          {verificandoCorreo ? (
            <VerificarCorreo
              email={email.trim()}
              gimnasioSlug={gimnasioSlug}
              onVerificado={(session) => {
                setVerificandoCorreo(false);
                completarSesion(session);
              }}
              onCancelar={() => setVerificandoCorreo(false)}
            />
          ) : (
          <form onSubmit={handleLogin} className="space-y-3.5" aria-busy={loading}>
            <div>
              <label htmlFor="login-gym-slug" className="block text-xs font-bold uppercase tracking-wider text-neutral-400 mb-1">
                Slug del gimnasio
              </label>
              <div className="group relative">
                <Building2 className="absolute left-3.5 top-3.5 h-4 w-4 text-neutral-500 transition-colors group-focus-within:text-white" />
                <input
                  id="login-gym-slug"
                  autoComplete="organization"
                  value={gimnasioSlug}
                  onChange={(e) => setGimnasioSlug(e.target.value)}
                  required
                  placeholder="spartan-gym"
                  className="w-full rounded-2xl border border-white/10 bg-[#121111] py-2.5 pl-11 pr-4 text-sm text-white placeholder-neutral-600 outline-none transition-all focus:border-white/30 focus:bg-[#181616] focus:ring-1 focus:ring-white/20"
                />
              </div>
            </div>
            <div>
              <label htmlFor="login-email" className="block text-xs font-bold uppercase tracking-wider text-neutral-400 mb-1">
                Correo electrónico
              </label>
              <div className="group relative">
                <Mail className="absolute left-3.5 top-3.5 h-4 w-4 text-neutral-500 transition-colors group-focus-within:text-white" />
                <input
                  id="login-email"
                  autoComplete="username"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  required
                  placeholder="tu.correo@ejemplo.com"
                  className="w-full rounded-2xl border border-white/10 bg-[#121111] py-2.5 pl-11 pr-4 text-sm text-white placeholder-neutral-600 outline-none transition-all focus:border-white/30 focus:bg-[#181616] focus:ring-1 focus:ring-white/20"
                />
              </div>
            </div>

            <div>
              <div className="flex items-center justify-between mb-1">
                <label htmlFor="login-password" className="text-xs font-bold uppercase tracking-wider text-neutral-400">
                  Contraseña
                </label>
                <button
                  type="button"
                  onClick={() => {
                    setShowRecovery((actual) => !actual);
                    setRecoveryEmail((actual) => actual || email);
                    setRecoveryMessage('');
                    setRecoveryError('');
                  }}
                  className="text-xs text-neutral-400 hover:text-white transition-colors"
                >
                  ¿Olvidaste tu contraseña?
                </button>
              </div>
              <div className="group relative">
                <Lock className="absolute left-3.5 top-3.5 h-4 w-4 text-neutral-500 transition-colors group-focus-within:text-white" />
                <input
                  id="login-password"
                  autoComplete="current-password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  placeholder="Tu contraseña"
                  className="w-full rounded-2xl border border-white/10 bg-[#121111] py-2.5 pl-11 pr-11 text-sm text-white placeholder-neutral-600 outline-none transition-all focus:border-white/30 focus:bg-[#181616] focus:ring-1 focus:ring-white/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute right-2 top-2 rounded p-1.5 text-neutral-400 transition-colors hover:text-white"
                  aria-label={showPassword ? 'Ocultar contraseña' : 'Mostrar contraseña'}
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <div>
              <label htmlFor="login-role" className="block text-xs font-bold uppercase tracking-wider text-neutral-400 mb-1">
                Rol <span className="font-normal text-neutral-500">(opcional)</span>
              </label>
              <div className="relative">
                <select
                  id="login-role"
                  value={role}
                  onChange={(e) => { setRole(e.target.value); setRolMalo(false); }}
                  aria-invalid={rolMalo}
                  className="w-full appearance-none rounded-2xl border border-white/10 bg-[#121111] px-4 py-2.5 text-sm text-white outline-none transition-all focus:border-white/30 focus:bg-[#181616] focus:ring-1 focus:ring-white/20"
                >
                  <option value="">Detectar automáticamente</option>
                  <option value="ROLE_RECEPCIONISTA">Recepcionista</option>
                  <option value="ROLE_ADMIN">Administrador</option>
                </select>
                <div className="pointer-events-none absolute inset-y-0 right-4 flex items-center text-neutral-500">
                  <span className="text-xs">▼</span>
                </div>
              </div>
            </div>

            {error && (
              <div role="alert" className="flex items-start gap-2.5 rounded-2xl border border-white/15 bg-white/[0.05] p-3 text-xs text-neutral-200">
                <AlertCircle className="h-4 w-4 shrink-0 text-white mt-0.5" />
                <span>{error}</span>
              </div>
            )}

            {activando && (
              <p role="status" className="text-center text-xs leading-4 text-gray-400">
                {MENSAJE_ACTIVANDO}
              </p>
            )}

            <button
              disabled={loading || activando}
              type="submit"
              className="w-full h-11 mt-1 rounded-2xl bg-black border border-white/25 text-white font-bold text-xs sm:text-sm tracking-wide uppercase transition-all duration-200 hover:bg-neutral-900 hover:border-white/40 active:scale-[0.98] disabled:opacity-50 disabled:cursor-wait shadow-xl shadow-black/80 flex items-center justify-center gap-2 cursor-pointer"
            >
              {loading || activando ? (
                <>
                  <span className="h-4 w-4 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                  <span>{activando ? 'Esperando al servidor…' : 'Iniciando sesión…'}</span>
                </>
              ) : (
                <>
                  <User className="h-4 w-4" />
                  <span>Iniciar sesión</span>
                </>
              )}
            </button>
            {loading && servidorLento && (
              <p role="status" className="text-center text-xs leading-4 text-gray-400">
                El servidor se está activando. La primera vez puede tardar hasta 4 minutos; no cierres la página.
              </p>
            )}
          </form>
          )}

          {clienteGoogle && !verificandoCorreo && (
            <div className="mt-3.5">
              <AccesoGoogle cliente={clienteGoogle} recibirCredencial={handleGoogle} ocupado={loading || activando} />
            </div>
          )}

          {showRecovery && (
            <form
              id="recovery-form"
              onSubmit={handleRecovery}
              className="mt-4 space-y-3 rounded-2xl border border-white/10 bg-white/[0.03] p-4 text-center animate-in fade-in duration-300"
            >
              <h2 className="text-xs font-black uppercase tracking-wide text-white">¿Olvidaste tu contraseña?</h2>
              <p className="text-xs leading-4 text-neutral-400">
                {usaCorreoIngresado
                  ? 'Enviaremos un enlace seguro al correo indicado arriba.'
                  : 'Ingresa tu correo para recibir un enlace de recuperación.'}
              </p>

              {!usaCorreoIngresado && (
                <div className="group relative">
                  <Mail className="absolute left-3.5 top-3 h-4 w-4 text-neutral-500" />
                  <input
                    aria-label="Correo electrónico" type="email"
                    value={recoveryEmail}
                    onChange={(e) => setRecoveryEmail(e.target.value)}
                    required
                    placeholder="tu.correo@ejemplo.com"
                    className="w-full rounded-xl border border-white/10 bg-[#121111] py-2 pl-11 pr-4 text-xs text-white placeholder-neutral-600 outline-none focus:border-white/30"
                  />
                </div>
              )}

              {recoveryError && (
                <div role="alert" className="text-xs text-neutral-300 bg-white/5 border border-white/10 rounded-xl p-2.5">
                  {recoveryError}
                </div>
              )}

              {recoveryMessage && (
                <div role="status" className="text-xs text-white bg-white/10 border border-white/20 rounded-xl p-2.5">
                  {recoveryMessage}
                </div>
              )}

              <button
                disabled={recoveryLoading}
                type="submit"
                className="w-full h-9 rounded-xl bg-white text-black font-bold text-xs uppercase tracking-wide transition-all hover:bg-neutral-200 active:scale-95"
              >
                {recoveryLoading ? 'Enviando…' : 'Enviar enlace'}
              </button>
            </form>
          )}

          <div className="mt-4 text-center text-xs text-neutral-500">
            ¿Aún no tienes una cuenta?{' '}
            <Link to={registro} className="font-bold text-white hover:underline ml-1">
              Regístrate aquí
            </Link>
          </div>
        </div>

        <footer className="text-center text-xs text-neutral-400 mt-4">
          © {new Date().getFullYear()} {nombreGimnasio} • Todos los derechos reservados.
        </footer>
      </div>

      <div className="hidden lg:flex lg:flex-col lg:justify-end superficie-oscura relative min-h-screen overflow-hidden bg-black p-10 xl:p-14">
        <img
          src={showcaseImage}
          alt="Atleta entrenando en un gimnasio"
          className="absolute inset-0 h-full w-full object-cover object-center brightness-90"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#070606] via-[#070606]/50 to-transparent" />

        <div className="relative z-10 max-w-lg border-l-2 border-[var(--accent-color,#e50914)] pl-6">
          <p className="mb-3 text-xs font-bold uppercase tracking-[0.16em] text-neutral-400">{nombreGimnasio}</p>
          <h2 className="auth-display text-5xl xl:text-6xl uppercase text-white">
            Tu entrenamiento,<br />en un solo sitio<span className="text-[var(--accent-color,#e50914)]">.</span>
          </h2>
          <p className="mt-4 text-sm leading-relaxed text-neutral-300">
            Consulta tu rutina, registra tu asistencia con QR y revisa el estado de tu membresía.
          </p>
        </div>
      </div>
    </main>
  );
};

export default Login;
