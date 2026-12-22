import { useEffect, useState } from 'react';
import { plataformaApi } from '../../services/api';
import EnlaceAcceso from './EnlaceAcceso';

/** Devolverle la entrada a un administrador: se elige a la persona y sale un enlace para enviarle. */
const RestaurarAcceso = ({ gimnasio, onCerrar }) => {
  const [administradores, setAdministradores] = useState(null);
  const [elegido, setElegido] = useState('');
  const [resultado, setResultado] = useState(null);
  const [generando, setGenerando] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let vigente = true;
    plataformaApi.administradores(gimnasio.id)
      .then((lista) => { if (vigente) setAdministradores(lista); })
      .catch((errorApi) => { if (vigente) setError(errorApi.message || 'No se pudo cargar a los administradores.'); });
    return () => { vigente = false; };
  }, [gimnasio.id]);

  const generar = async (evento) => {
    evento.preventDefault();
    setGenerando(true);
    setError('');
    try {
      const { enlace, vence } = await plataformaApi.enlaceAcceso(gimnasio.id, elegido);
      setResultado({ enlace, vence, nombre: administradores.find(({ id }) => id === elegido)?.nombre });
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo generar el enlace.');
    } finally {
      setGenerando(false);
    }
  };

  const cerrar = (
    <button type="button" onClick={onCerrar} disabled={generando}
      className="rounded-xl border border-white/10 px-4 py-2.5 text-sm font-bold text-gray-300 transition-colors hover:bg-white/10 disabled:opacity-60">
      {resultado ? 'Listo' : 'Cancelar'}
    </button>
  );

  if (resultado) {
    return (
      <div className="mt-4 space-y-4 border-t border-white/10 pt-4">
        <p className="text-sm text-gray-300">Envíale este enlace a <strong className="text-white">{resultado.nombre}</strong> para que elija una contraseña nueva.</p>
        <EnlaceAcceso enlace={resultado.enlace} vence={resultado.vence} />
        {cerrar}
      </div>
    );
  }

  return (
    <form onSubmit={generar} className="mt-4 space-y-4 border-t border-white/10 pt-4">
      <fieldset>
        <legend className="text-sm font-bold text-white">¿A quién le devuelves el acceso?</legend>
        {!administradores && !error && <p role="status" className="mt-2 text-sm text-gray-400">Cargando administradores…</p>}
        {administradores?.length === 0 && <p className="mt-2 text-sm text-gray-400">Este gimnasio no tiene administradores activos.</p>}
        <div className="mt-2 space-y-1">
          {administradores?.map(({ id, nombre, correo }) => (
            <label key={id} className="flex cursor-pointer items-start gap-3 rounded-xl p-2.5 transition-colors hover:bg-white/5">
              <input type="radio" name={`admin-${gimnasio.id}`} value={id} checked={elegido === id}
                onChange={() => setElegido(id)} disabled={generando} className="mt-1 shrink-0 accent-red-600" />
              <span className="min-w-0">
                <span className="block text-sm font-medium text-white">{nombre}</span>
                <span className="block break-all text-xs text-gray-400">{correo}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <p className="text-xs leading-5 text-gray-400">
        Al generarlo se cierran sus sesiones abiertas y deja de servir cualquier enlace anterior.
      </p>
      {error && <p role="alert" className="text-sm font-medium text-red-400">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <button type="submit" disabled={!elegido || generando}
          className="rounded-xl bg-red-600 px-4 py-2.5 text-sm font-bold text-white transition-colors hover:bg-red-700 disabled:opacity-60">
          {generando ? 'Generando…' : 'Generar enlace'}
        </button>
        {cerrar}
      </div>
    </form>
  );
};

export default RestaurarAcceso;
