import { useCallback, useEffect, useState } from 'react';
import { plataformaApi } from '../../services/api';
import { fechaYHora, haceCuanto } from '../../utils/fechaLocal';
import { plural } from '../../utils/textos';
import Estado from './Estado';

const DOS_DIAS = 2 * 24 * 60 * 60 * 1000;

/** Cómo está el servidor: correo, respaldo y fallos. Los fallos también llegan por correo. */
const Sistema = () => {
  const [datos, setDatos] = useState(null);
  const [error, setError] = useState('');
  const [ocupado, setOcupado] = useState(false);
  const pedir = useCallback(() => plataformaApi.sistema()
    .then((sistema) => { setDatos(sistema); setError(''); })
    .catch(() => setError('No se pudo cargar el estado del sistema.')), []);
  useEffect(() => { void pedir(); }, [pedir]);

  const cambiar = async (accion) => {
    if (ocupado) return;
    setOcupado(true);
    try {
      setDatos(await accion());
      setError('');
    } catch {
      setError('No se pudo guardar el cambio. Inténtalo de nuevo.');
    } finally {
      setOcupado(false);
    }
  };

  return (
    <div className="pf-pila">
      <h1 className="pf-h1">Sistema</h1>
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">{error}</p>
          <button type="button" onClick={pedir} className="pf-boton">Reintentar</button>
        </div>
      )}
      {!datos && !error && <p role="status" className="pf-suave">Cargando…</p>}
      {datos && (
        <>
          <div className="pf-politica">
            <Correo correo={datos.correo} ocupado={ocupado} onQuitar={() => cambiar(plataformaApi.quitarCorreosFallidos)} />
            <Respaldo ultimo={datos.ultimoRespaldo} />
          </div>
          <section aria-labelledby="titulo-fallos" className="pf-panel pf-pila-corta">
            <h2 id="titulo-fallos" className="pf-h2">Fallos del servidor</h2>
            {datos.incidentes.length === 0 ? <p>Sin fallos en los últimos 30 días.</p> : (
              <ul className="pf-lista">
                {datos.incidentes.map((incidente) => (
                  <li key={incidente.id} className="pf-titular">
                    <div className="min-w-0">
                      <strong>{incidente.mensaje}</strong>
                      <p className="pf-nota">
                        {plural(incidente.veces, 'vez', 'veces')}. La última: {fechaYHora(incidente.ultimaVez)}.{' '}
                        {incidente.origen}{incidente.excepcion && `, ${incidente.excepcion}`}
                      </p>
                    </div>
                    <button type="button" aria-disabled={ocupado} aria-label={`Marcar como resuelto: ${incidente.mensaje}`}
                      onClick={() => cambiar(() => plataformaApi.resolverIncidente(incidente.id))} className="pf-boton pf-boton-chico">Resuelto</button>
                  </li>
                ))}
              </ul>
            )}
            <p className="pf-nota">Aquí no se guardan datos de clientes. El detalle de cada fallo está en el registro del servidor.</p>
          </section>
        </>
      )}
    </div>
  );
};

const Correo = ({ correo, ocupado, onQuitar }) => {
  const estado = !correo.configurado ? { etiqueta: 'Sin configurar', tono: 'peligro' }
    : correo.fallidos || correo.pendientes ? { etiqueta: 'Con problemas', tono: 'aviso' } : { etiqueta: 'Funcionando', tono: 'ok' };
  return (
    <section aria-labelledby="titulo-correo" className="pf-panel pf-pila-corta">
      <h2 id="titulo-correo" className="pf-h2">Correo</h2>
      <Estado {...estado} />
      {!correo.configurado && <p>No sale ningún correo: ni códigos de registro, ni avisos. Faltan las variables del proveedor en el servidor.</p>}
      {correo.pendientes > 0 && <p>{plural(correo.pendientes, 'correo espera', 'correos esperan')} para reintentarse.</p>}
      {correo.fallidos > 0 && <p>{plural(correo.fallidos, 'correo no salió', 'correos no salieron')} después de varios intentos.</p>}
      {correo.ultimoError && <p className="pf-nota">Lo que contestó el proveedor: {correo.ultimoError}</p>}
      {correo.fallidos > 0 && <div><button type="button" aria-disabled={ocupado} onClick={onQuitar} className="pf-boton pf-boton-chico">Quitar de la lista</button></div>}
    </section>
  );
};

const Respaldo = ({ ultimo }) => {
  const [ahora] = useState(() => Date.now());
  const estado = !ultimo ? { etiqueta: 'Sin configurar', tono: 'peligro' }
    : ahora - new Date(ultimo).getTime() > DOS_DIAS ? { etiqueta: 'Atrasado', tono: 'peligro' } : { etiqueta: 'Al día', tono: 'ok' };
  return (
    <section aria-labelledby="titulo-respaldo" className="pf-panel pf-pila-corta">
      <h2 id="titulo-respaldo" className="pf-h2">Respaldo</h2>
      <Estado {...estado} />
      <p>{ultimo ? `La última copia terminó ${haceCuanto(ultimo).toLowerCase()} (${fechaYHora(ultimo)}).` : 'Todavía no se ha hecho ninguna copia automática de la base de datos.'}</p>
    </section>
  );
};

export default Sistema;
