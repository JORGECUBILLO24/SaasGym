import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { RefreshCw } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { fechaCorta, fechaYHora } from '../../utils/fechaLocal';
import RestaurarAcceso from './RestaurarAcceso';

const BOTON = 'rounded-xl border border-white/10 px-4 py-2.5 text-sm font-bold text-gray-300 transition-colors hover:bg-white/10 disabled:opacity-60';

/** Todos los gimnasios con sus cifras, y lo que se puede hacer con cada uno. */
const GimnasiosPlataforma = () => {
  const [gimnasios, setGimnasios] = useState(null);
  const [monedas, setMonedas] = useState({});
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState('');

  const pedir = useCallback(() => plataformaApi.listar()
    .then((lista) => {
      setGimnasios(lista);
      setMonedas(Object.fromEntries(lista.map((gimnasio) => [gimnasio.id, gimnasio.moneda || 'NIO'])));
      setError('');
    })
    .catch(() => setError('No se pudo cargar la lista de gimnasios.'))
    .finally(() => setCargando(false)), []);

  useEffect(() => {
    void pedir();
  }, [pedir]);

  const actualizar = () => {
    setCargando(true);
    void pedir();
  };

  const alCambiarEstado = (id, activo) => {
    setGimnasios((lista) => lista.map((gimnasio) => (gimnasio.id === id ? { ...gimnasio, activo } : gimnasio)));
  };

  const alCambiarMoneda = (id, moneda) => {
    setGimnasios((lista) => lista.map((gimnasio) => (gimnasio.id === id ? { ...gimnasio, moneda } : gimnasio)));
  };

  const alSeleccionarMoneda = (id, moneda) => {
    setMonedas((actuales) => ({ ...actuales, [id]: moneda }));
  };

  return (
    <div className="workspace-page text-white">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-black tracking-tight text-white">Gimnasios</h1>
        <button type="button" onClick={actualizar} disabled={cargando} className={`${BOTON} inline-flex items-center gap-2`}>
          <RefreshCw size={16} aria-hidden="true" /> Actualizar
        </button>
      </div>

      {error && <p role="alert" className="rounded-xl border border-error/30 bg-error/10 p-3 text-sm font-medium text-error">{error}</p>}
      {!gimnasios && cargando && <p role="status" className="text-sm text-gray-400">Cargando gimnasios…</p>}
      {gimnasios?.length === 0 && (
        <p className="rounded-2xl border border-white/10 bg-[#090909] p-8 text-center text-sm text-gray-400">
          Todavía no hay gimnasios.{' '}
          <Link to="/plataforma/registrar" className="font-bold text-white underline underline-offset-4">Registra el primero</Link>
        </p>
      )}

      <div className="grid items-start gap-4 xl:grid-cols-2">
        {gimnasios?.map((gimnasio) => (
          <Gimnasio
            key={gimnasio.id}
            gimnasio={gimnasio}
            moneda={monedas[gimnasio.id] ?? gimnasio.moneda ?? 'NIO'}
            onCambiarEstado={alCambiarEstado}
            onCambiarMoneda={alCambiarMoneda}
            onSeleccionarMoneda={alSeleccionarMoneda}
          />
        ))}
      </div>
    </div>
  );
};

const Gimnasio = ({ gimnasio, moneda, onCambiarEstado, onCambiarMoneda, onSeleccionarMoneda }) => {
  const [panel, setPanel] = useState('');
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const [aviso, setAviso] = useState('');
  const abrir = (nombre) => {
    setPanel(nombre);
    setError('');
    setAviso('');
  };

  const cambiarEstado = async (activo) => {
    setGuardando(true);
    setError('');
    setAviso('');
    try {
      const respuesta = await plataformaApi.cambiarEstado(gimnasio.id, activo);
      onCambiarEstado(gimnasio.id, respuesta.activo);
      setPanel('');
      setAviso(respuesta.activo
        ? 'Reactivado. Sus cuentas tienen que volver a iniciar sesión.'
        : 'Suspendido. Nadie puede entrar y se cerraron sus sesiones.');
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo cambiar el estado.');
    } finally {
      setGuardando(false);
    }
  };

  const guardarMoneda = async () => {
    setGuardando(true);
    setError('');
    setAviso('');
    try {
      const respuesta = await plataformaApi.cambiarMoneda(gimnasio.id, moneda);
      onSeleccionarMoneda(gimnasio.id, respuesta.moneda);
      onCambiarMoneda(gimnasio.id, respuesta.moneda);
      setAviso(`Moneda actualizada a ${respuesta.moneda}. Los montos guardados no se convierten.`);
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo cambiar la moneda.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <article className="min-w-0 rounded-2xl border border-white/10 bg-[#090909] p-5">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="break-words text-lg font-black text-white">{gimnasio.nombre}</h2>
          <p className="break-all font-mono text-xs text-gray-400">{gimnasio.slug}</p>
        </div>
        <span className={`shrink-0 rounded-lg px-2.5 py-1 text-xs font-bold ${gimnasio.activo ? 'bg-ok/10 text-ok' : 'bg-aviso/10 text-aviso'}`}>
          {gimnasio.activo ? 'Activo' : 'Suspendido'}
        </span>
      </div>

      <dl className="mt-4 grid grid-cols-2 gap-x-4 gap-y-3 sm:grid-cols-3">
        <Dato etiqueta="Socios registrados" valor={gimnasio.sociosRegistrados} />
        <Dato etiqueta="Con acceso hoy" valor={gimnasio.sociosConAccesoHoy} />
        <Dato etiqueta="Sucursales" valor={gimnasio.sucursales} />
        <Dato etiqueta="Alta" valor={fechaCorta(gimnasio.fechaAlta) || 'Sin dato'} />
        <Dato etiqueta="Última actividad" valor={fechaYHora(gimnasio.ultimaActividad) || 'Sin actividad'} ancho />
      </dl>

      <div className="mt-4 border-t border-white/10 pt-4">
        <label htmlFor={`moneda-${gimnasio.id}`} className="mb-2 block text-xs font-bold text-gray-300">
          Moneda del gimnasio
        </label>
        <div className="flex flex-wrap gap-2">
          <select
            id={`moneda-${gimnasio.id}`}
            value={moneda}
            onChange={(evento) => onSeleccionarMoneda(gimnasio.id, evento.target.value)}
            disabled={guardando}
            className="min-w-40 rounded-xl border border-white/10 bg-[#111] px-3 py-2.5 text-sm text-white"
          >
            <option value="NIO">Córdobas (C$)</option>
            <option value="USD">Dólares (US$)</option>
          </select>
          <button type="button" onClick={guardarMoneda} disabled={guardando || moneda === gimnasio.moneda}
            className={BOTON}>
            {guardando ? 'Guardando…' : 'Guardar moneda'}
          </button>
        </div>
        <p className="mt-2 text-xs text-amber-200">
          Al cambiarla, los montos guardados no se convierten.
        </p>
      </div>

      {aviso && <p role="status" className="mt-4 text-sm text-gray-300">{aviso}</p>}
      {error && <p role="alert" className="mt-4 text-sm font-medium text-error">{error}</p>}

      {!panel && (
        <div className="mt-4 flex flex-wrap gap-2 border-t border-white/10 pt-4">
          <button type="button" onClick={() => abrir('acceso')} disabled={guardando} className={BOTON}>Restaurar acceso</button>
          {gimnasio.activo
            ? <button type="button" onClick={() => abrir('suspender')} className={BOTON}>Suspender</button>
            : <button type="button" onClick={() => cambiarEstado(true)} disabled={guardando} className={BOTON}>{guardando ? 'Reactivando…' : 'Reactivar'}</button>}
        </div>
      )}

      {panel === 'suspender' && (
        <div className="mt-4 space-y-3 border-t border-white/10 pt-4">
          <p className="text-sm font-bold text-white">¿Suspender {gimnasio.nombre}?</p>
          <p className="text-sm text-gray-300">Nadie de ese gimnasio podrá entrar y se cerrarán todas sus sesiones. No se borra nada.</p>
          <div className="flex flex-wrap gap-2">
            <button type="button" onClick={() => cambiarEstado(false)} disabled={guardando}
              className="rounded-xl bg-red-600 px-4 py-2.5 text-sm font-bold text-white transition-colors hover:bg-red-700 disabled:opacity-60">
              {guardando ? 'Suspendiendo…' : 'Sí, suspender'}
            </button>
            <button type="button" onClick={() => abrir('')} disabled={guardando} className={BOTON}>Cancelar</button>
          </div>
        </div>
      )}

      {panel === 'acceso' && <RestaurarAcceso gimnasio={gimnasio} onCerrar={() => abrir('')} />}
    </article>
  );
};

const Dato = ({ etiqueta, valor, ancho }) => (
  <div className={ancho ? 'col-span-2' : ''}>
    <dt className="text-xs text-gray-400">{etiqueta}</dt>
    <dd className="mt-0.5 text-sm font-bold tabular-nums text-white">{valor}</dd>
  </div>
);

export default GimnasiosPlataforma;
