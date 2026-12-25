import { useCallback } from 'react';
import { Plus } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { cuantoDescuenta, estadoPromocion } from '../../utils/descuentos';
import { fechaDia } from '../../utils/fechaLocal';
import { plural } from '../../utils/textos';
import Estado from './Estado';
import { EliminarPromocion, FormularioPromocion } from './FormulariosPromocion';
import { useListaConDialogos } from './useListaConDialogos';

const ESTADOS = {
  VIGENTE: { etiqueta: 'Se ofrece', tono: 'ok' },
  FUTURA: { etiqueta: 'Todavía no empieza', tono: 'acento' },
  TERMINADA: { etiqueta: 'Terminó', tono: 'neutro' },
  RETIRADA: { etiqueta: 'Retirada', tono: 'neutro' },
};

const fechas = ({ empiezaEl, terminaEl }) => {
  if (empiezaEl && terminaEl) return `Del ${fechaDia(empiezaEl)} al ${fechaDia(terminaEl)}`;
  if (empiezaEl) return `Desde el ${fechaDia(empiezaEl)}`;
  return terminaEl ? `Hasta el ${fechaDia(terminaEl)}` : 'Sin fechas';
};

/** Los descuentos que se ofrecen a los clientes: cuánto, por cuánto tiempo, a qué plan y hasta cuándo. */
const PromocionesPlataforma = () => {
  const pedirTodo = useCallback(async () => {
    const [promociones, planes] = await Promise.all([plataformaApi.promociones(), plataformaApi.planes()]);
    return { promociones, planes };
  }, []);
  const { datos, error, aviso, avisoRef, abierto, pedir, abrir, cerrar, alTerminar } = useListaConDialogos(pedirTodo);

  return (
    <div className="pf-pila">
      <div className="pf-titular">
        <h1 className="pf-h1">Promociones</h1>
        {datos && <button type="button" onClick={() => abrir('editar')} className="pf-boton pf-boton-principal"><Plus size={16} aria-hidden="true" /> Crear promoción</button>}
      </div>
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">No se pudieron cargar las promociones.</p>
          <button type="button" onClick={pedir} className="pf-boton">Reintentar</button>
        </div>
      )}
      {aviso && <p ref={avisoRef} tabIndex={-1} role="status" className="pf-aviso">{aviso}</p>}
      {!datos && !error && <p role="status" className="pf-suave">Cargando promociones…</p>}
      {datos?.promociones.length === 0 && (
        <p className="pf-panel">
          Todavía no hay promociones. Crea una para darla a varios clientes; un descuento para uno solo se pone en su página.
        </p>
      )}
      {datos?.promociones.length > 0 && (
        <div className="pf-panel pf-tabla-marco">
          <table role="table" aria-label="Promociones" className="pf-tabla pf-tabla-promociones">
            <thead role="rowgroup">
              <tr role="row">
                {['Promoción', 'Descuenta', 'Dura', 'Plan', 'Se ofrece', 'Página principal', 'Clientes'].map((columna) => <th key={columna} role="columnheader" scope="col">{columna}</th>)}
                <th role="columnheader" scope="col"><span className="sr-only">Acciones</span></th>
              </tr>
            </thead>
            <tbody role="rowgroup">
              {datos.promociones.map((promocion) => (
                <tr key={promocion.id} role="row">
                  <td role="cell"><strong>{promocion.nombre}</strong><div><Estado {...ESTADOS[estadoPromocion(promocion)]} /></div></td>
                  <td role="cell" data-etiqueta="Descuenta" className="pf-cifra">{cuantoDescuenta(promocion, promocion.moneda)}</td>
                  <td role="cell" data-etiqueta="Dura">{promocion.meses ? plural(promocion.meses, 'mes', 'meses') : 'Mientras sea cliente'}</td>
                  <td role="cell" data-etiqueta="Plan">{promocion.plan || 'Cualquiera'}</td>
                  <td role="cell" data-etiqueta="Se ofrece">{fechas(promocion)}</td>
                  <td role="cell" data-etiqueta="Página principal">{promocion.publica ? 'Se anuncia' : 'No'}</td>
                  <td role="cell" data-etiqueta="Clientes" className="pf-cifra">{promocion.gimnasios}</td>
                  <td role="cell">
                    <div className="pf-acciones">
                      <button type="button" onClick={() => abrir('editar', promocion)} aria-label={`Editar ${promocion.nombre}`} className="pf-boton pf-boton-chico">Editar</button>
                      <button type="button" onClick={() => abrir('eliminar', promocion)} aria-label={`Eliminar ${promocion.nombre}`} className="pf-boton pf-boton-chico pf-boton-quitar">Eliminar</button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {abierto?.nombre === 'editar' && <FormularioPromocion promocion={abierto.elemento} planes={datos.planes} onHecho={alTerminar} onCerrar={cerrar} />}
      {abierto?.nombre === 'eliminar' && <EliminarPromocion promocion={abierto.elemento} onHecho={alTerminar} onCerrar={cerrar} />}
    </div>
  );
};

export default PromocionesPlataforma;
