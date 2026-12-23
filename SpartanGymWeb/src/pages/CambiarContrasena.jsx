import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { authApi, authStorage } from '../services/api';
import { AvisoError, AvisoServidor, BotonAcceso, CampoClave, MarcoAcceso } from '../components/acceso/Acceso';
import { errorDeClave } from '../utils/claves';
import { esErrorDeArranque, useDespertarApi } from '../utils/despertarApi';
import { FOTOS } from '../utils/fotosGimnasio';
import { MARCA_PRODUCTO, useMarcaAcceso } from '../utils/marcaAcceso';
import { NOMBRE_PRODUCTO } from '../utils/marcaProducto';
import { esPlataforma, rutaInicio } from '../utils/rutasPorRol';

/**
 * Primer inicio con la contraseña temporal que puso administración (HU-05). La API bloquea
 * todo lo demás con 403 CAMBIO_PASSWORD_REQUERIDO hasta que se cambie aquí.
 */
const CambiarContrasena = () => {
  const navigate = useNavigate();
  const { state } = useLocation();
  const { activando, reintentar } = useDespertarApi();
  // La cuenta de plataforma no es de ningún gimnasio: no lleva la marca que recuerde el navegador.
  const [enPlataforma] = useState(() => esPlataforma(authStorage.getUser()?.rol));
  const marcaGimnasio = useMarcaAcceso(enPlataforma ? '' : authStorage.getGymSlugConocido());
  const marca = enPlataforma ? { ...MARCA_PRODUCTO, nombre: `Plataforma ${NOMBRE_PRODUCTO}` } : marcaGimnasio;

  const [actual, setActual] = useState('');
  const [nueva, setNueva] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [error, setError] = useState('');
  const [errores, setErrores] = useState({});
  const [servidorArrancando, setServidorArrancando] = useState(false);
  const [loading, setLoading] = useState(false);

  const guardar = async (evento) => {
    evento.preventDefault();
    setError('');
    setServidorArrancando(false);
    const nuevos = {
      actual: actual ? '' : 'Escribe la contraseña con la que entraste.',
      nueva: errorDeClave(nueva) || (nueva === actual ? 'La nueva contraseña debe ser distinta de la que usaste para entrar.' : ''),
      confirmacion: nueva === confirmacion ? '' : 'Las contraseñas nuevas no coinciden.',
    };
    // Con una contraseña que no sirve, todavía no se reclama la segunda.
    if (nuevos.nueva) nuevos.confirmacion = '';
    setErrores(nuevos);
    const malo = Object.keys(nuevos).find((campo) => nuevos[campo]);
    if (malo) {
      document.getElementById(`cambio-${malo}`)?.focus();
      return;
    }

    setLoading(true);
    try {
      const sesion = await authApi.cambiarPassword({ passwordActual: actual, passwordNueva: nueva });
      authStorage.setSession(sesion);
      const destino = state?.destino || rutaInicio(sesion?.rol);
      navigate(destino, { replace: true });
    } catch (errorApi) {
      if (esErrorDeArranque(errorApi) && errorApi.status) {
        reintentar();
        setServidorArrancando(true);
      } else if (/^(la|esa) contraseña/i.test(errorApi.message || '') && !/actual/i.test(errorApi.message)) {
        setErrores({ nueva: errorApi.message });
        document.getElementById('cambio-nueva')?.focus();
      } else {
        setError(errorApi.message || 'No se pudo cambiar la contraseña.');
      }
    } finally {
      setLoading(false);
    }
  };

  const campo = (nombre, valor, cambiar) => ({
    id: `cambio-${nombre}`,
    required: true,
    value: valor,
    error: errores[nombre],
    onChange: (nuevo) => { cambiar(nuevo); setErrores({ ...errores, [nombre]: '' }); },
  });

  return (
    <MarcoAcceso
      marca={marca}
      titulo="Crea tu contraseña"
      descripcion={enPlataforma
        ? 'Elige una distinta de la que usaste para entrar.'
        : 'Entraste con una contraseña temporal. Elige una nueva para continuar.'}
      frase="Tu contraseña es solo tuya"
      apoyo="Aquí la cambias, y nadie más puede verla."
      foto={FOTOS.sentadilla}
    >
      <form onSubmit={guardar} noValidate aria-busy={loading}>
        <CampoClave {...campo('actual', actual, setActual)} etiqueta={enPlataforma ? 'Contraseña actual' : 'Contraseña temporal'} autoComplete="current-password" />
        <CampoClave {...campo('nueva', nueva, setNueva)} etiqueta="Nueva contraseña" conRequisitos />
        <CampoClave {...campo('confirmacion', confirmacion, setConfirmacion)} etiqueta="Escríbela otra vez" />
        {(activando || servidorArrancando) && <AvisoServidor />}
        {error && <AvisoError>{error}</AvisoError>}
        <BotonAcceso ocupado={loading || activando}>{loading ? 'Guardando…' : 'Guardar y continuar'}</BotonAcceso>
      </form>
    </MarcoAcceso>
  );
};

export default CambiarContrasena;
