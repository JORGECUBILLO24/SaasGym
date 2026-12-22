import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AlertCircle } from 'lucide-react';
import { authApi, authStorage } from '../../services/api';
import { guardarCuentaActual } from '../../utils/cuentaActual';
import { MENSAJE_ACTIVANDO, esErrorDeArranque, useDespertarApi } from '../../utils/despertarApi';
import { rutaInicio } from '../../utils/rutasPorRol';
import { COLORES_PLATAFORMA } from './coloresPlataforma';

const CLASE_CAMPO = 'mt-2 w-full rounded-xl border border-white/10 bg-[#111] px-4 py-3 text-sm text-white outline-none transition-colors focus:border-red-600';

/** La puerta de la plataforma. No pide gimnasio: esta cuenta no pertenece a ninguno. */
const AccesoPlataforma = () => {
  const navigate = useNavigate();
  const { activando, reintentar } = useDespertarApi();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [entrando, setEntrando] = useState(false);

  const entrar = async (evento) => {
    evento.preventDefault();
    setError('');
    setEntrando(true);
    try {
      const sesion = await authApi.loginPlataforma(email.trim(), password);
      const destino = rutaInicio(sesion.rol);
      authStorage.setSession(sesion);
      guardarCuentaActual({ username: sesion.email, role: 'Plataforma', loggedAt: new Date().toISOString() });
      if (sesion.debeCambiarPassword) {
        navigate('/cambiar-contrasena', { replace: true, state: { destino } });
      } else {
        navigate(destino, { replace: true });
      }
    } catch (errorApi) {
      if (esErrorDeArranque(errorApi)) reintentar();
      setError(errorApi.status
        ? errorApi.message
        : 'No se pudo conectar con el servidor. Revisa tu conexión e inténtalo de nuevo.');
    } finally {
      setEntrando(false);
    }
  };

  return (
    <main style={COLORES_PLATAFORMA} className="admin-theme flex min-h-dvh flex-col items-center justify-center bg-[#050505] p-4 text-white">
      <section className="w-full max-w-sm rounded-2xl border border-white/10 bg-[#090909] p-6 sm:p-8">
        <h1 className="text-2xl font-black tracking-tight text-white">Plataforma SaasGym</h1>
        <p className="mt-2 text-sm text-gray-400">Entra para administrar los gimnasios.</p>

        <form onSubmit={entrar} className="mt-6 space-y-4" aria-busy={entrando}>
          <div>
            <label htmlFor="plataforma-correo" className="text-sm font-medium text-gray-300">Correo electrónico</label>
            <input id="plataforma-correo" type="email" autoComplete="username" required value={email}
              onChange={(evento) => setEmail(evento.target.value)} className={CLASE_CAMPO} />
          </div>
          <div>
            <label htmlFor="plataforma-password" className="text-sm font-medium text-gray-300">Contraseña</label>
            <input id="plataforma-password" type="password" autoComplete="current-password" required value={password}
              onChange={(evento) => setPassword(evento.target.value)} className={CLASE_CAMPO} />
          </div>

          {error && (
            <p role="alert" className="flex items-start gap-2 rounded-xl border border-red-500/20 bg-red-500/10 p-3 text-sm text-red-400">
              <AlertCircle size={16} className="mt-0.5 shrink-0" /> <span>{error}</span>
            </p>
          )}
          {activando && <p role="status" className="text-xs leading-5 text-gray-400">{MENSAJE_ACTIVANDO}</p>}

          <button type="submit" disabled={entrando || activando}
            className="w-full rounded-xl bg-red-600 py-3 text-sm font-bold text-white transition-colors hover:bg-red-700 disabled:cursor-wait disabled:opacity-60">
            {entrando ? 'Entrando…' : 'Entrar'}
          </button>
        </form>
      </section>
      <Link to="/login" className="mt-6 text-sm text-gray-400 underline underline-offset-4 hover:text-white">
        ¿Trabajas en un gimnasio? Entra por aquí
      </Link>
    </main>
  );
};

export default AccesoPlataforma;
