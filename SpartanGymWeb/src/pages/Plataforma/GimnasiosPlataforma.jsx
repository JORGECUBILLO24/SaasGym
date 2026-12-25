import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useNavigationType, useSearchParams } from 'react-router-dom';
import { ArrowDown, ArrowUp, RefreshCw } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { formatearMoneda } from '../../utils/configuracionApp';
import { fechaDia, fechaYHora, haceCuanto } from '../../utils/fechaLocal';
import {
  COLUMNAS, FILTROS, estadoGimnasio, etiquetaSuscripcion, filtrarGimnasios, necesitanAtencion, nombreAdministradores, ordenarGimnasios, plazo, suscripcionDe,
} from '../../utils/suscripcion';
import Estado from './Estado';

const URGENTES = 5;
const numero = new Intl.NumberFormat('en-US');

/** Lleva al detalle, y con él la dirección de esta lista para poder volver a ella. */
const Nombre = ({ gimnasio }) => (
  <Link to={`/plataforma/gimnasios/${gimnasio.id}`} state={{ lista: useLocation().search }} className="pf-nombre">{gimnasio.nombre}</Link>
);

/** Todos los gimnasios: cómo va el conjunto, a cuáles hay que mirar y la lista completa. */
const GimnasiosPlataforma = () => {
  const [gimnasios, setGimnasios] = useState(null);
  const [resumen, setResumen] = useState(null);
  const [errorLista, setErrorLista] = useState(false);
  const [errorResumen, setErrorResumen] = useState(false);
  const [cargando, setCargando] = useState(true);

  const pedir = useCallback(() => Promise.all([
    plataformaApi.listar().then((lista) => { setGimnasios(lista); setErrorLista(false); }).catch(() => setErrorLista(true)),
    plataformaApi.resumen().then((datos) => { setResumen(datos); setErrorResumen(false); }).catch(() => setErrorResumen(true)),
  ]).finally(() => setCargando(false)), []);

  useEffect(() => { void pedir(); }, [pedir]);

  const actualizar = () => {
    setCargando(true);
    void pedir();
  };

  return (
    <div className="pf-pila">
      <div className="pf-titular">
        <h1 className="pf-h1">Gimnasios</h1>
        <button type="button" onClick={actualizar} disabled={cargando} className="pf-boton">
          <RefreshCw size={16} aria-hidden="true" /> Actualizar
        </button>
      </div>

      {errorLista && <p role="alert" className="pf-error">No se pudo cargar la lista de gimnasios.</p>}
      {errorResumen && <p role="alert" className="pf-error">No se pudo cargar el resumen.</p>}
      {resumen && <Resumen resumen={resumen} />}
      {!gimnasios && cargando && <p role="status" className="pf-suave">Cargando gimnasios…</p>}
      {gimnasios?.length === 0 && (
        <p className="pf-panel">
          Todavía no hay gimnasios. <Link to="/plataforma/registrar" className="pf-enlace">Registra el primero</Link>
        </p>
      )}
      {gimnasios?.length > 0 && (
        <>
          <Atencion gimnasios={gimnasios} />
          <Lista gimnasios={gimnasios} />
        </>
      )}
    </div>
  );
};

const Resumen = ({ resumen }) => {
  const { gimnasiosActivos, sociosConAcceso, ingresoMensualEsperado, cobrosPorVencer, cobrosVencidos, suspendidosPorPago } = resumen;
  const pendientes = [
    cobrosVencidos > 0 && `${cobrosVencidos} ${cobrosVencidos === 1 ? 'vencido' : 'vencidos'}`,
    suspendidosPorPago > 0 && `${suspendidosPorPago} sin pagar`,
  ].filter(Boolean);
  return (
    <section aria-label="Resumen">
      <dl className="pf-panel pf-resumen">
        <div><dt>Gimnasios activos</dt><dd>{numero.format(gimnasiosActivos)}</dd></div>
        <div><dt>Socios con acceso</dt><dd>{numero.format(sociosConAcceso)}</dd></div>
        <div>
          <dt>Ingreso mensual esperado</dt>
          {ingresoMensualEsperado.length
            ? ingresoMensualEsperado.map(({ moneda, total }) => <dd key={moneda}>{formatearMoneda(total, moneda)}</dd>)
            : <dd className="pf-vacio">Sin cobros activos</dd>}
        </div>
        <div>
          <dt>Cobros por vencer</dt>
          <dd>{numero.format(cobrosPorVencer)}</dd>
          {pendientes.length > 0 && <dd className="pf-nota">Además, {pendientes.join(' y ')}</dd>}
        </div>
      </dl>
    </section>
  );
};

const Atencion = ({ gimnasios }) => {
  const [todos, setTodos] = useState(false);
  const lista = useMemo(() => necesitanAtencion(gimnasios), [gimnasios]);
  if (!lista.length) return null;
  return (
    <section aria-labelledby="titulo-atencion" className="pf-panel pf-atencion">
      <header><h2 id="titulo-atencion" className="pf-h2">Necesitan atención</h2></header>
      <ul>
        {(todos ? lista : lista.slice(0, URGENTES)).map(({ gimnasio, motivos, tono }) => (
          <li key={gimnasio.id}>
            <Nombre gimnasio={gimnasio} />
            <Estado etiqueta={motivos.join('. ')} tono={tono} />
          </li>
        ))}
      </ul>
      {!todos && lista.length > URGENTES && (
        <footer><button type="button" onClick={() => setTodos(true)} className="pf-boton pf-boton-chico">Ver los {lista.length}</button></footer>
      )}
    </section>
  );
};

const Lista = ({ gimnasios }) => {
  // En la dirección, para volver del detalle a la misma lista.
  const [parametros, setParametros] = useSearchParams();
  const { key } = useLocation();
  const tipo = useNavigationType();
  // Lo que se escribe vive aquí: la dirección se actualiza después, y el campo perdería letras.
  const [busqueda, setBusqueda] = useState(parametros.get('buscar') || '');
  const [paginaVista, setPaginaVista] = useState(key);
  if (key !== paginaVista) {
    setPaginaVista(key);
    // REPLACE es esta misma lista escribiendo; lo demás es el menú o el botón Atrás.
    if (tipo !== 'REPLACE') setBusqueda(parametros.get('buscar') || '');
  }
  const filtro = parametros.get('mostrar') || '';
  const orden = parametros.get('orden') || 'nombre';
  const descendente = orden.startsWith('-');
  const campo = orden.replace(/^-/, '');
  const Flecha = descendente ? ArrowDown : ArrowUp;

  const poner = (cambios) => setParametros((actuales) => {
    const siguientes = new URLSearchParams(actuales);
    Object.entries({ buscar: busqueda, ...cambios }).forEach(([clave, valor]) => (valor ? siguientes.set(clave, valor) : siguientes.delete(clave)));
    return siguientes;
  }, { replace: true });

  const buscar = (texto, cambios) => {
    setBusqueda(texto);
    poner({ buscar: texto, ...cambios });
  };

  const ordenarPor = (columna) => {
    const alReves = columna.campo === campo ? !descendente : Boolean(columna.mayorPrimero);
    poner({ orden: `${alReves ? '-' : ''}${columna.campo}` });
  };

  const visibles = useMemo(
    () => ordenarGimnasios(filtrarGimnasios(gimnasios, { busqueda, filtro }), campo, descendente),
    [gimnasios, busqueda, filtro, campo, descendente],
  );

  return (
    <>
      <div className="pf-herramientas">
        <label className="pf-campo">
          <span>Buscar gimnasio</span>
          <input type="search" value={busqueda} onChange={(evento) => buscar(evento.target.value)} placeholder="Nombre, administrador o n.º" className="pf-entrada" />
        </label>
        <label className="pf-campo">
          <span>Mostrar</span>
          <select value={filtro} onChange={(evento) => poner({ mostrar: evento.target.value })} className="pf-entrada">
            {FILTROS.map(({ valor, etiqueta }) => <option key={valor} value={valor}>{etiqueta}</option>)}
          </select>
        </label>
        <div className="pf-solo-angosto">
          <label className="pf-campo">
            <span>Ordenar por</span>
            <select value={campo} onChange={(evento) => ordenarPor(COLUMNAS.find((columna) => columna.campo === evento.target.value))} className="pf-entrada">
              {COLUMNAS.map((columna) => <option key={columna.campo} value={columna.campo}>{columna.etiqueta}</option>)}
            </select>
          </label>
          <button type="button" aria-label="Invertir el orden" onClick={() => poner({ orden: `${descendente ? '' : '-'}${campo}` })} className="pf-boton">
            <Flecha size={16} aria-hidden="true" />
          </button>
        </div>
        <p aria-live="polite" className="pf-nota pf-cifra">{visibles.length} de {gimnasios.length}</p>
      </div>

      {visibles.length === 0 ? (
        <p className="pf-panel">
          Ningún gimnasio coincide.{' '}
          <button type="button" onClick={() => buscar('', { mostrar: '' })} className="pf-enlace">Quitar filtros</button>
        </p>
      ) : (
        <div className="pf-panel pf-tabla-marco">
          {/* Los roles van escritos: en pantallas angostas las filas se apilan y el navegador los perdería. */}
          <table role="table" aria-label="Gimnasios" className="pf-tabla">
            <thead role="rowgroup">
              <tr role="row">
                {COLUMNAS.map((columna) => {
                  const elegida = columna.campo === campo;
                  return (
                    <th key={columna.campo} role="columnheader" scope="col" className={columna.numero ? 'pf-numero' : undefined}
                      aria-sort={elegida ? (descendente ? 'descending' : 'ascending') : undefined}>
                      <button type="button" onClick={() => ordenarPor(columna)}>
                        {columna.etiqueta}{elegida && <Flecha size={14} aria-hidden="true" />}
                      </button>
                    </th>
                  );
                })}
              </tr>
            </thead>
            <tbody role="rowgroup">{visibles.map((gimnasio) => <Fila key={gimnasio.id} gimnasio={gimnasio} />)}</tbody>
          </table>
        </div>
      )}
    </>
  );
};

const Fila = ({ gimnasio }) => {
  const suscripcion = suscripcionDe(gimnasio);
  const { proximoCobro, diasRestantes } = suscripcion;
  return (
    <tr role="row">
      <td role="cell">
        <Nombre gimnasio={gimnasio} /><small>{gimnasio.numero ? `N.º ${gimnasio.numero}, ` : ''}{gimnasio.slug}</small>
        {gimnasio.administradores?.length > 0 && <small>{nombreAdministradores(gimnasio)}</small>}
      </td>
      <td role="cell"><Estado {...estadoGimnasio(gimnasio)} /></td>
      <td role="cell" data-etiqueta="Suscripción"><Estado {...etiquetaSuscripcion(suscripcion)} />{gimnasio.plan && <small>{gimnasio.plan}</small>}</td>
      <td role="cell" data-etiqueta="Próximo cobro" className="pf-cifra">
        {proximoCobro ? <>{fechaDia(proximoCobro)}<small>{plazo(diasRestantes)}</small></> : <span className="pf-suave">Ninguno</span>}
      </td>
      <td role="cell" data-etiqueta="Socios con acceso" className="pf-numero pf-cifra">{numero.format(gimnasio.sociosConAccesoHoy)}</td>
      <td role="cell" data-etiqueta="Sucursales" className="pf-numero pf-cifra">{gimnasio.sucursales}</td>
      <td role="cell" data-etiqueta="Última actividad" title={fechaYHora(gimnasio.ultimaActividad) || undefined}>
        {haceCuanto(gimnasio.ultimaActividad) || <span className="pf-suave">Sin actividad</span>}
      </td>
    </tr>
  );
};

export default GimnasiosPlataforma;
