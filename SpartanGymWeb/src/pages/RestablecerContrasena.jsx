import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi, authStorage } from '../services/api';
import { AvisoError, AvisoServidor, BotonAcceso, CampoClave, MarcoAcceso } from '../components/acceso/Acceso';
import { errorDeClave } from '../utils/claves';
import { esErrorDeArranque, useDespertarApi } from '../utils/despertarApi';
import { FOTOS } from '../utils/fotosGimnasio';
import { useMarcaAcceso } from '../utils/marcaAcceso';

const RestablecerContrasena = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { activando, reintentar } = useDespertarApi();
  // El token se lee una vez y se quita de la barra de direcciones: así no queda en el historial
  // del navegador ni se reenvía a otros sitios como página de origen.
  const [token] = useState(() => (searchParams.get('token') || '').trim());
  const [gimnasioSlug] = useState(() => (searchParams.get('gimnasio') || '').trim().toLowerCase());
  useEffect(() => {
    if (searchParams.has('token')) {
      window.history.replaceState(null, '', window.location.pathname);
    }
  }, [searchParams]);

  const marca = useMarcaAcceso(gimnasioSlug || authStorage.getGymSlugConocido());

  // Con su gimnasio ya puesto, el dueño no tiene que adivinar el identificador para entrar.
  const rutaLogin = gimnasioSlug ? `/login?gimnasio=${encodeURIComponent(gimnasioSlug)}` : '/login';

  const [password, setPassword] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [mensaje, setMensaje] = useState('');
  const [error, setError] = useState('');
  const [errores, setErrores] = useState({});
  const [servidorArrancando, setServidorArrancando] = useState(false);
  const [loading, setLoading] = useState(false);

  const guardar = async (evento) => {
    evento.preventDefault();
    setMensaje('');
    setError('');
    setServidorArrancando(false);

    if (!token) {
      setError('Este enlace está incompleto. Ábrelo de nuevo desde el correo o solicita uno nuevo.');
      return;
    }
    const nuevos = {
      nueva: errorDeClave(password),
      confirmacion: password === confirmacion ? '' : 'Las contraseñas no coinciden.',
    };
    // Con una contraseña que no sirve, todavía no se reclama la segunda.
    if (nuevos.nueva) nuevos.confirmacion = '';
    setErrores(nuevos);
    const malo = Object.keys(nuevos).find((campo) => nuevos[campo]);
    if (malo) {
      document.getElementById(`restablecer-${malo}`)?.focus();
      return;
    }

    setLoading(true);
    try {
      const response = await authApi.restablecerPassword({ token, password, gimnasioSlug });
      setMensaje(response?.mensaje || 'Contraseña actualizada correctamente.');
      setTimeout(() => navigate(rutaLogin, { replace: true }), 1600);
    } catch (errorApi) {
      if (esErrorDeArranque(errorApi) && errorApi.status) {
        reintentar();
        setServidorArrancando(true);
      } else if (/^(la|esa) contraseña/i.test(errorApi.message || '')) {
        setErrores({ nueva: errorApi.message });
        document.getElementById('restablecer-nueva')?.focus();
      } else {
        setError(errorApi.message || 'No se pudo actualizar la contraseña.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <MarcoAcceso
      marca={marca}
      volver="/"
      titulo="Crea otra contraseña"
      descripcion="Al guardarla podrás entrar con ella."
      frase="Tu contraseña es solo tuya"
      apoyo="Aquí la cambias, y nadie más puede verla."
      foto={FOTOS.sentadilla}
    >
      <form onSubmit={guardar} noValidate aria-busy={loading}>
        <CampoClave
          id="restablecer-nueva"
          etiqueta="Nueva contraseña"
          conRequisitos
          required
          value={password}
          onChange={(valor) => { setPassword(valor); setErrores({ ...errores, nueva: '' }); }}
          error={errores.nueva}
        />
        <CampoClave
          id="restablecer-confirmacion"
          etiqueta="Escríbela otra vez"
          required
          value={confirmacion}
          onChange={(valor) => { setConfirmacion(valor); setErrores({ ...errores, confirmacion: '' }); }}
          error={errores.confirmacion}
        />

        {mensaje && <p role="status" className="acceso-aviso">{mensaje}</p>}
        {(activando || servidorArrancando) && <AvisoServidor />}
        {error && (
          <AvisoError>
            <p>{error}</p>
            <Link to={rutaLogin} className="acceso-enlace">Pedir un enlace nuevo</Link>
          </AvisoError>
        )}

        <BotonAcceso ocupado={loading || activando}>{loading ? 'Guardando…' : 'Guardar nueva contraseña'}</BotonAcceso>
      </form>
    </MarcoAcceso>
  );
};

export default RestablecerContrasena;
