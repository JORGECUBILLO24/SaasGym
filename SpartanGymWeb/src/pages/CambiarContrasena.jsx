import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { AlertCircle, KeyRound } from 'lucide-react';
import { authApi, authStorage } from '../services/api';
import { useLogosApp } from '../utils/logosApp';
import { obtenerNombreGimnasio, useConfiguracionApp } from '../utils/configuracionApp';
import { esPlataforma, rutaInicio } from '../utils/rutasPorRol';
import { CampoPassword } from './RestablecerContrasena.jsx';

/**
 * Primer inicio con la contraseña temporal que puso administración (HU-05). La API bloquea
 * todo lo demás con 403 CAMBIO_PASSWORD_REQUERIDO hasta que se cambie aquí.
 */
const CambiarContrasena = () => {
  const navigate = useNavigate();
  const { state } = useLocation();
  const logos = useLogosApp();
  const configuracion = useConfiguracionApp();
  // La cuenta de plataforma no es de ningún gimnasio: no lleva la marca que recuerde el navegador.
  const [enPlataforma] = useState(() => esPlataforma(authStorage.getUser()?.rol));
  const nombreGimnasio = enPlataforma ? 'Plataforma SaasGym' : obtenerNombreGimnasio(configuracion);
  const logoAcceso = enPlataforma ? '' : logos.acceso || logos.principal;

  const [actual, setActual] = useState('');
  const [nueva, setNueva] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [error, setError] = useState('');
  const [campoMalo, setCampoMalo] = useState('');
  const [loading, setLoading] = useState(false);

  const guardar = async (evento) => {
    evento.preventDefault();
    setError('');
    setCampoMalo('');
    if (nueva !== confirmacion) {
      setError('Las contraseñas nuevas no coinciden.');
      setCampoMalo('confirmacion');
      return;
    }
    if (nueva === actual) {
      setError('La nueva contraseña debe ser distinta de la que usaste para entrar.');
      setCampoMalo('nueva');
      return;
    }

    setLoading(true);
    try {
      const sesion = await authApi.cambiarPassword({ passwordActual: actual, passwordNueva: nueva });
      authStorage.setSession(sesion);
      const destino = state?.destino || rutaInicio(sesion?.rol);
      navigate(destino, { replace: true });
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo cambiar la contraseña.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <main className="auth-screen relative flex min-h-screen flex-col items-center justify-center overflow-hidden bg-black p-4">
      <div
        className="auth-photograph absolute inset-0 bg-cover bg-center opacity-20"
        style={enPlataforma ? undefined : { backgroundImage: `url(${logos.fondoLogin})` }}
      />
      <div className="auth-scrim absolute inset-0 bg-gradient-to-b from-black/55 via-black/80 to-black" />

      <div className="relative z-10 mb-10">
        {logoAcceso ? (
          <img src={logoAcceso} alt={nombreGimnasio} width="512" height="512" decoding="async" className="h-auto w-32 object-contain sm:w-36" />
        ) : <span className="text-lg font-black uppercase tracking-wide text-white">{nombreGimnasio}</span>}
      </div>

      <section className="auth-panel relative z-10 w-full max-w-sm rounded-2xl border border-white/10 bg-[#0c0c0d] p-6 sm:p-8">
        <div className="mb-6 text-center">
          <p className="text-xs font-black uppercase tracking-[0.25em] text-red-500">Primer inicio</p>
          <h1 className="mt-2 text-2xl font-black text-white">Crea tu contraseña</h1>
          <p className="mt-2 text-xs text-gray-400">
            {enPlataforma
              ? 'Elige una distinta de la que usaste para entrar.'
              : 'Entraste con una contraseña temporal. Elige una nueva para continuar.'}
          </p>
        </div>

        <form onSubmit={guardar} className="space-y-5">
          <CampoPassword
            id="cambio-actual"
            label={enPlataforma ? 'Contraseña actual' : 'Contraseña temporal'}
            value={actual}
            onChange={setActual}
            placeholder={enPlataforma ? 'La que usaste para entrar' : 'La que te dio administración'}
            minLength={1}
          />
          <CampoPassword
            id="cambio-nueva"
            label="Nueva contraseña"
            value={nueva}
            onChange={(valor) => { setNueva(valor); setCampoMalo(''); }}
            conError={campoMalo === 'nueva'}
            placeholder="Mínimo 8 caracteres"
          />
          <CampoPassword
            id="cambio-confirmacion"
            label="Confirmar contraseña"
            value={confirmacion}
            onChange={(valor) => { setConfirmacion(valor); setCampoMalo(''); }}
            conError={campoMalo === 'confirmacion'}
            placeholder="Repite la nueva contraseña"
          />

          {error && (
            <div role="alert" className="flex items-start gap-2 rounded-xl border border-error/30 bg-error/10 p-3 text-xs text-error">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={loading}
            className="mt-2 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-red-600 py-3.5 font-bold text-white shadow-lg shadow-red-900/20 transition-all hover:bg-red-700 active:scale-[0.98] disabled:cursor-wait disabled:bg-red-900"
          >
            <KeyRound size={17} />
            {loading ? 'Guardando...' : 'Guardar y continuar'}
          </button>
        </form>
      </section>
    </main>
  );
};

export default CambiarContrasena;
