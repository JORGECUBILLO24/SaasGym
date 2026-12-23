import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { guardarCuentaActual, mensajeDelUltimoCierre } from '../utils/cuentaActual';
import { authApi, authStorage } from '../services/api';
import { errorDeCorreo } from '../utils/claves';
import { sincronizarConfiguracionRemota } from '../utils/configuracionApp';
import { useMarcaAcceso } from '../utils/marcaAcceso';
import { rutaInicio } from '../utils/rutasPorRol';
import AccesoGoogle from '../components/AccesoGoogle';
import VerificarCorreo from '../components/VerificarCorreo';
import { Building2, Mail } from 'lucide-react';
import { AvisoError, AvisoServidor, BotonAcceso, CampoClave, CampoSelector, CampoTexto, MarcoAcceso } from '../components/acceso/Acceso';
import { esErrorDeArranque, useDespertarApi } from '../utils/despertarApi';

const clienteGoogle = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim();

// Los roles que entran por aquí. La cuenta de plataforma tiene su propia puerta.
const roleLabels = {
  ROLE_ADMIN: 'Administrador',
  ROLE_RECEPCIONISTA: 'Recepcionista',
};

const SEGUNDOS_ANTES_DE_AVISAR = 6;

const Login = () => {
  const [role, setRole] = useState('');
  // 'entrar' | 'recuperar' (pedir el enlace para la contraseña).
  const [vista, setVista] = useState('entrar');
  // ?gimnasio=slug llega en los enlaces de los correos (credenciales, recuperación): así el código
  // del gimnasio viene precargado y no hay que adivinarlo.
  const [slugDelEnlace] = useState(() => (new URLSearchParams(window.location.search).get('gimnasio') || '').trim().toLowerCase());
  const [gimnasioSlug, setGimnasioSlug] = useState(() => slugDelEnlace || authStorage.getGymSlugConocido());
  // La marca se pide al terminar de escribir el código, no con cada letra.
  const [slugMarca, setSlugMarca] = useState(gimnasioSlug);
  const [cambiandoGimnasio, setCambiandoGimnasio] = useState(!gimnasioSlug);
  const marca = useMarcaAcceso(slugMarca);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState(mensajeDelUltimoCierre);
  const [errores, setErrores] = useState({});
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
  const [rolMalo, setRolMalo] = useState(false);

  const completarSesion = (session) => {
    const apiRole = session.rol?.toUpperCase();
    const selectedRole = role?.toUpperCase();
    if (selectedRole && apiRole !== selectedRole) {
      setError('El rol seleccionado no coincide con el usuario autenticado.');
      setRolMalo(true);
      window.setTimeout(() => document.getElementById('login-role')?.focus());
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
    // El panel usa la marca y la moneda guardadas: se traen las del gimnasio al que se acaba de entrar.
    void sincronizarConfiguracionRemota();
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

  const errorDeCodigo = () => (gimnasioSlug.trim() ? '' : 'Escribe el código de tu gimnasio.');

  /** Deja los errores junto a cada campo y el foco en el primero. Devuelve true si no hay ninguno. */
  const revisar = (nuevos) => {
    setErrores(nuevos);
    const primero = Object.keys(nuevos).find((campo) => nuevos[campo]);
    if (!primero) return true;
    if (primero === 'gimnasio') setCambiandoGimnasio(true);
    // El campo del código puede aparecer en este mismo cambio.
    window.setTimeout(() => document.getElementById(`login-${primero}`)?.focus());
    return false;
  };

  const handleLogin = async (e) => {
    e?.preventDefault();
    setError('');
    setRolMalo(false);
    const completo = revisar({
      gimnasio: errorDeCodigo(),
      email: errorDeCorreo(email),
      password: password ? '' : 'Escribe tu contraseña.',
    });
    if (!completo) return;
    setSlugMarca(gimnasioSlug.trim().toLowerCase());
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
    if (!revisar({ gimnasio: errorDeCodigo() })) return;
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
    if (!revisar({ gimnasio: errorDeCodigo(), email: errorDeCorreo(email) })) return;

    try {
      setRecoveryLoading(true);
      await authApi.solicitarRestablecimiento(email.trim(), gimnasioSlug);
      setRecoveryMessage('Si ese correo tiene una cuenta, te enviamos un enlace para crear otra contraseña. Revisa también el correo no deseado.');
    } catch (err) {
      setRecoveryError((err.status && err.message) || 'No se pudo solicitar el enlace de recuperación.');
    } finally {
      setRecoveryLoading(false);
    }
  };

  const cambiarVista = (nueva) => {
    setVista(nueva);
    setError('');
    setErrores({});
    setRecoveryMessage('');
    setRecoveryError('');
  };

  // El enlace manda; si no, el gimnasio con el que se está entrando.
  const slugConocido = slugDelEnlace || (marca.esProducto ? '' : slugMarca);
  const consulta = slugConocido ? `?gimnasio=${encodeURIComponent(slugConocido)}` : '';
  const inicio = slugDelEnlace ? `/g/${encodeURIComponent(slugDelEnlace)}` : '/';
  const servidorArrancando = activando || (loading && servidorLento) || marca.estado === 'activando';
  const gimnasioNoExiste = marca.estado === 'no-existe' && slugMarca === gimnasioSlug.trim().toLowerCase();

  const gimnasioNoDisponible = marca.estado === 'no-disponible' && slugMarca === gimnasioSlug.trim().toLowerCase();
  const avisoGimnasio = (gimnasioNoExiste && 'No encontramos un gimnasio con ese código.')
    || (gimnasioNoDisponible && 'Este gimnasio no está disponible por ahora. Habla con tu gimnasio.') || '';

  const campoGimnasio = cambiandoGimnasio || avisoGimnasio ? (
    <CampoTexto
      id="login-gimnasio"
      etiqueta="Código del gimnasio"
      icono={Building2}
      autoComplete="organization"
      autoCapitalize="none"
      spellCheck={false}
      value={gimnasioSlug}
      onChange={(valor) => { setGimnasioSlug(valor); setErrores({ ...errores, gimnasio: '' }); }}
      onBlur={() => setSlugMarca(gimnasioSlug.trim().toLowerCase())}
      required
      error={errores.gimnasio || avisoGimnasio}
      ayuda="Es el nombre corto de tu gimnasio, con guiones en vez de espacios. Por ejemplo: mi-gimnasio."
    />
  ) : (
    <div className="acceso-fila">
      <p>Gimnasio: <strong>{marca.esProducto ? gimnasioSlug : marca.nombre}</strong></p>
      <button type="button" className="acceso-enlace" aria-label="Cambiar gimnasio" onClick={() => setCambiandoGimnasio(true)}>Cambiar</button>
    </div>
  );

  const campoCorreo = (
    <CampoTexto
      id="login-email"
      etiqueta="Correo electrónico"
      icono={Mail}
      autoComplete="username"
      type="email"
      value={email}
      onChange={(valor) => { setEmail(valor); setErrores({ ...errores, email: '' }); }}
      required
      error={errores.email}
    />
  );

  const comun = { marca, volver: inicio, frase: 'Tu gimnasio, en un solo lugar' };

  if (verificandoCorreo) {
    return (
      <MarcoAcceso {...comun} paso="codigo" apoyo="Así sabemos que el correo es tuyo." titulo="Confirma tu correo">
        <VerificarCorreo
          email={email.trim()}
          gimnasioSlug={gimnasioSlug}
          onVerificado={(session) => {
            setVerificandoCorreo(false);
            completarSesion(session);
          }}
          onCancelar={() => setVerificandoCorreo(false)}
        />
      </MarcoAcceso>
    );
  }

  if (vista === 'recuperar') {
    return (
      <MarcoAcceso
        {...comun}
        paso="recuperar"
        apoyo="Pide aquí el enlace para volver a entrar."
        titulo="¿Olvidaste tu contraseña?"
        descripcion="Escribe tu correo y te enviamos un enlace para crear otra."
      >
        <form onSubmit={handleRecovery} noValidate aria-busy={recoveryLoading}>
          {campoGimnasio}
          {campoCorreo}
          {servidorArrancando && <AvisoServidor />}
          {recoveryError && <AvisoError>{recoveryError}</AvisoError>}
          {recoveryMessage && <p role="status" className="acceso-aviso">{recoveryMessage}</p>}
          <BotonAcceso ocupado={recoveryLoading}>{recoveryLoading ? 'Enviando…' : 'Enviar enlace'}</BotonAcceso>
        </form>
        <p className="acceso-pie">
          <button type="button" className="acceso-enlace" onClick={() => cambiarVista('entrar')}>Volver a iniciar sesión</button>
        </p>
      </MarcoAcceso>
    );
  }

  return (
    <MarcoAcceso {...comun} paso="entrar" apoyo="Entra para ver tus socios, tus cobros y las entradas del día." titulo="Iniciar sesión" descripcion="Para administración y recepción. Los socios entran desde la app.">
      <form onSubmit={handleLogin} noValidate aria-busy={loading}>
        {campoGimnasio}
        {campoCorreo}
        <div>
          <CampoClave
            id="login-password"
            etiqueta="Contraseña"
            autoComplete="current-password"
            value={password}
            onChange={(valor) => { setPassword(valor); setErrores({ ...errores, password: '' }); }}
            required
            error={errores.password}
          />
          <button type="button" className="acceso-enlace" onClick={() => cambiarVista('recuperar')}>¿Olvidaste tu contraseña?</button>
        </div>
        <CampoSelector
          id="login-role"
          etiqueta="Rol"
          opcional
          value={role}
          onChange={(valor) => { setRole(valor); setRolMalo(false); setError(''); }}
          error={rolMalo ? error : ''}
        >
          <option value="">Detectar automáticamente</option>
          <option value="ROLE_RECEPCIONISTA">Recepcionista</option>
          <option value="ROLE_ADMIN">Administrador</option>
        </CampoSelector>

        {error && !rolMalo && <AvisoError>{error}</AvisoError>}
        {servidorArrancando && <AvisoServidor />}

        <BotonAcceso ocupado={loading || activando}>
          {activando ? 'Esperando al servidor…' : loading ? 'Iniciando sesión…' : 'Iniciar sesión'}
        </BotonAcceso>
      </form>

      {clienteGoogle && <AccesoGoogle cliente={clienteGoogle} recibirCredencial={handleGoogle} ocupado={loading || activando} />}

      <p className="acceso-pie">
        ¿Eres socio y no tienes cuenta? <Link className="acceso-enlace" to={`/registro${consulta}`}>Crear cuenta</Link>
      </p>
    </MarcoAcceso>
  );
};

export default Login;
