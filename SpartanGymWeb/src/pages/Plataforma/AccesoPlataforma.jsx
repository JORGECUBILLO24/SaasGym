import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AlertCircle } from 'lucide-react';
import { authApi, authStorage } from '../../services/api';
import { guardarCuentaActual } from '../../utils/cuentaActual';
import { MENSAJE_ACTIVANDO, esErrorDeArranque, useDespertarApi } from '../../utils/despertarApi';
import { rutaInicio } from '../../utils/rutasPorRol';
import { COLORES_PLATAFORMA } from './coloresPlataforma';
import './plataforma.css';

/** La puerta de la plataforma. No pide gimnasio: esta cuenta no pertenece a ninguno. */
const AccesoPlataforma = () => {
  const navigate = useNavigate();
  const { activando, reintentar } = useDespertarApi();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [codigo, setCodigo] = useState('');
  const [pideCodigo, setPideCodigo] = useState(false);
  const [error, setError] = useState('');
  const [entrando, setEntrando] = useState(false);

  const entrar = async (evento) => {
    evento.preventDefault();
    setError('');
    setEntrando(true);
    try {
      const sesion = await authApi.loginPlataforma(email.trim(), password, ...(pideCodigo ? [codigo] : []));
      const destino = rutaInicio(sesion.rol);
      authStorage.setSession(sesion);
      guardarCuentaActual({ username: sesion.email, role: 'Plataforma', loggedAt: new Date().toISOString() });
      if (sesion.debeCambiarPassword) {
        navigate('/cambiar-contrasena', { replace: true, state: { destino } });
      } else {
        navigate(destino, { replace: true });
      }
    } catch (errorApi) {
      if (errorApi.codigo === 'FALTA_CODIGO') {
        setPideCodigo(true);
        return;
      }
      if (esErrorDeArranque(errorApi)) reintentar();
      setError(errorApi.status
        ? errorApi.message
        : 'No se pudo conectar con el servidor. Revisa tu conexión e inténtalo de nuevo.');
    } finally {
      setEntrando(false);
    }
  };

  return (
    <main style={COLORES_PLATAFORMA} className="plataforma admin-theme items-center justify-center p-4">
      <form onSubmit={entrar} aria-busy={entrando} className="pf-panel w-full max-w-sm">
        <h1 className="pf-h1">Plataforma SaasGym</h1>
        <p className="pf-suave mt-1">Entra para administrar los gimnasios.</p>

        <div className="mt-6 space-y-4">
          <div>
            <label htmlFor="plataforma-correo" className="mb-1 block text-sm font-semibold">Correo electrónico</label>
            <input id="plataforma-correo" type="email" autoComplete="username" required value={email}
              onChange={(evento) => setEmail(evento.target.value)} className="pf-entrada" />
          </div>
          <div>
            <label htmlFor="plataforma-password" className="mb-1 block text-sm font-semibold">Contraseña</label>
            <input id="plataforma-password" type="password" autoComplete="current-password" required value={password}
              onChange={(evento) => setPassword(evento.target.value)} className="pf-entrada" />
          </div>

          {pideCodigo && (
            <div>
              <label htmlFor="plataforma-codigo" className="mb-1 block text-sm font-semibold">Código de tu aplicación o de respaldo</label>
              <input id="plataforma-codigo" autoComplete="one-time-code" autoFocus required maxLength={12} value={codigo}
                onChange={(evento) => setCodigo(evento.target.value)} className="pf-entrada" />
            </div>
          )}

          {error && (
            <p role="alert" className="pf-error flex items-start gap-2">
              <AlertCircle size={16} className="mt-0.5 shrink-0" /> <span>{error}</span>
            </p>
          )}
          {activando && <p role="status" className="pf-nota">{MENSAJE_ACTIVANDO}</p>}

          <button type="submit" disabled={entrando || activando}
            className="pf-boton pf-boton-principal w-full">
            {entrando ? 'Entrando…' : 'Entrar'}
          </button>
        </div>
      </form>
      <Link to="/login" className="pf-enlace mt-6 text-sm">
        ¿Trabajas en un gimnasio? Entra por aquí
      </Link>
    </main>
  );
};

export default AccesoPlataforma;
