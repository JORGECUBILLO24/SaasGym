import { Link, useSearchParams } from 'react-router-dom';
import { useMemo, useState } from 'react';
import { formatearMoneda } from '../../utils/configuracionApp';
import { buscarClientes, estadoGimnasio, etiquetaSuscripcion, suscripcionDe } from '../../utils/suscripcion';
import Estado from './Estado';

const SIN_PLAN = 'ninguno';
const COLUMNAS = ['N.º', 'Gimnasio', 'Administrador', 'Plan', 'Paga al mes', 'Estado'];

const paga = (gimnasio) => {
  const { estado, total, monedaCobro } = suscripcionDe(gimnasio);
  return estado === 'SIN_COBRO' ? 'Sin cobro' : formatearMoneda(total, monedaCobro);
};
/** Cerrado es lo primero que hay que saber; si está abierto, importa cómo va su pago. */
const situacion = (gimnasio) => (gimnasio.activo ? etiquetaSuscripcion(suscripcionDe(gimnasio)) : estadoGimnasio(gimnasio));

/** Quién tiene cada plan. Se busca por número, id, gimnasio o administrador. */
const ClientesPorPlan = ({ gimnasios, planes, error, onReintentar }) => {
  // En la dirección, para encontrar la misma búsqueda al volver de un cliente.
  const [parametros, setParametros] = useSearchParams();
  const [busqueda, setBusqueda] = useState(parametros.get('buscar') || '');
  const planId = parametros.get('plan') || '';

  const poner = (cambios) => setParametros((actuales) => {
    const siguientes = new URLSearchParams(actuales);
    Object.entries({ buscar: busqueda, ...cambios }).forEach(([clave, valor]) => (valor ? siguientes.set(clave, valor) : siguientes.delete(clave)));
    return siguientes;
  }, { replace: true });
  const buscar = (texto, cambios) => {
    setBusqueda(texto);
    poner({ buscar: texto, ...cambios });
  };

  const visibles = useMemo(() => buscarClientes(gimnasios || [], busqueda)
    .filter((gimnasio) => !planId || (planId === SIN_PLAN ? !gimnasio.planId : gimnasio.planId === planId))
    .sort((a, b) => a.numero - b.numero), [gimnasios, busqueda, planId]);

  return (
    <section id="clientes" aria-labelledby="titulo-clientes" className="pf-pila">
      <h2 id="titulo-clientes" tabIndex={-1} className="pf-h2">Clientes y sus planes</h2>
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">No se pudieron cargar los clientes.</p>
          <button type="button" onClick={onReintentar} className="pf-boton">Reintentar</button>
        </div>
      )}
      {!gimnasios && !error && <p role="status" className="pf-suave">Cargando clientes…</p>}
      {gimnasios?.length === 0 && <p className="pf-panel">Todavía no hay clientes. <Link to="/plataforma/registrar" className="pf-enlace">Registra el primero</Link></p>}
      {gimnasios?.length > 0 && (
        <>
          <div className="pf-herramientas">
            <label className="pf-campo">
              <span>Buscar cliente</span>
              <input type="search" value={busqueda} onChange={(evento) => buscar(evento.target.value)} placeholder="N.º, administrador o gimnasio" className="pf-entrada" />
            </label>
            <label className="pf-campo">
              <span>Plan</span>
              <select value={planId} onChange={(evento) => poner({ plan: evento.target.value })} className="pf-entrada">
                <option value="">Todos</option>
                {planes.map(({ id, nombre }) => <option key={id} value={id}>{nombre}</option>)}
                <option value={SIN_PLAN}>Sin plan</option>
              </select>
            </label>
            <p aria-live="polite" className="pf-nota pf-cifra">{visibles.length} de {gimnasios.length}</p>
          </div>
          {visibles.length === 0 ? (
            <p className="pf-panel">
              Ningún cliente coincide.{' '}
              <button type="button" onClick={() => buscar('', { plan: '' })} className="pf-enlace">Quitar filtros</button>
            </p>
          ) : (
            <div className="pf-panel pf-tabla-marco">
              <table role="table" aria-label="Clientes" className="pf-tabla pf-tabla-clientes">
                <thead role="rowgroup"><tr role="row">{COLUMNAS.map((columna) => <th key={columna} role="columnheader" scope="col">{columna}</th>)}</tr></thead>
                <tbody role="rowgroup">
                  {visibles.map((gimnasio) => (
                    <tr key={gimnasio.id} role="row">
                      <td role="cell" data-etiqueta="N.º" className="pf-cifra">{gimnasio.numero}</td>
                      <td role="cell"><Link to={`/plataforma/gimnasios/${gimnasio.id}`} className="pf-nombre">{gimnasio.nombre}</Link><small>{gimnasio.slug}</small></td>
                      <td role="cell" data-etiqueta="Administrador">
                        {gimnasio.administradores?.length
                          ? gimnasio.administradores.map(({ id, nombre, correo }) => <div key={id}>{nombre}<small className="break-all">{correo}</small></div>)
                          : <span className="pf-suave">Ninguno activo</span>}
                      </td>
                      <td role="cell" data-etiqueta="Plan">{gimnasio.plan || <span className="pf-suave">Sin plan</span>}</td>
                      <td role="cell" data-etiqueta="Paga al mes" className="pf-cifra">{paga(gimnasio)}</td>
                      <td role="cell" data-etiqueta="Estado"><Estado {...situacion(gimnasio)} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </section>
  );
};

export default ClientesPorPlan;
