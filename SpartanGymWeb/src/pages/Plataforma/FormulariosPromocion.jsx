import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { plataformaApi } from '../../services/api';
import { formatearMoneda } from '../../utils/configuracionApp';
import { conDescuento, cuantoDescuenta, primerosMeses, promocionSirve } from '../../utils/descuentos';
import { fechaDia } from '../../utils/fechaLocal';
import { plural } from '../../utils/textos';
import { Campo, Casilla, Entrada, SelectorMoneda } from './Campos';
import Dialogo from './Dialogo';

const numeroONada = (texto) => (String(texto).trim() === '' ? null : Number(texto));

/** «20 % menos los primeros 3 meses» */
export const describirDescuento = ({ tipo, valor, meses }, moneda) => (
  `${cuantoDescuenta({ tipo, valor }, moneda)} menos ${primerosMeses(meses) || 'cada mes, mientras sea cliente'}`
);

/** Cuánto rebaja y por cuánto tiempo. `moneda` fija, o `onMoneda` para elegirla. */
const CamposDescuento = ({ datos: { tipo, valor, meses, moneda }, poner, eligeMoneda }) => (
  <>
    <div className="pf-dos">
      <Campo etiqueta="Descuenta">
        <select value={tipo} onChange={(evento) => poner({ tipo: evento.target.value })} className="pf-entrada">
          <option value="PORCENTAJE">Un porcentaje</option>
          <option value="MONTO">Un monto fijo</option>
        </select>
      </Campo>
      <Campo etiqueta={tipo === 'PORCENTAJE' ? 'Porcentaje' : 'Monto al mes'}>
        <Entrada type="number" inputMode="decimal" required min={0.01} max={tipo === 'PORCENTAJE' ? 100 : undefined} step={0.01} value={valor} onValor={(nuevo) => poner({ valor: nuevo })} />
      </Campo>
      {eligeMoneda && tipo === 'MONTO' && <SelectorMoneda etiqueta="Moneda" valor={moneda} onValor={(nueva) => poner({ moneda: nueva })} />}
      <Campo etiqueta="Cuántos meses">
        <Entrada type="number" min={1} max={36} step={1} placeholder="Sin fin" value={meses} onValor={(nuevos) => poner({ meses: nuevos })} />
      </Campo>
    </div>
    <p className="pf-nota">Deja los meses vacíos si el descuento no termina mientras sea cliente.</p>
  </>
);

const useCampos = (iniciales) => {
  const [datos, setDatos] = useState(iniciales);
  return [datos, (cambio) => setDatos((actuales) => ({ ...actuales, ...cambio }))];
};

/** Crea una promoción, o edita `promocion` si viene. */
export const FormularioPromocion = ({ promocion, planes, onHecho, onCerrar }) => {
  const [datos, poner] = useCampos({
    nombre: promocion?.nombre || '',
    tipo: promocion?.tipo || 'PORCENTAJE',
    valor: String(promocion?.valor ?? ''),
    moneda: promocion?.moneda || 'USD',
    meses: String(promocion?.meses ?? ''),
    planId: promocion?.planId || '',
    empiezaEl: promocion?.empiezaEl || '',
    terminaEl: promocion?.terminaEl || '',
    publica: promocion?.publica ?? false,
    activa: promocion?.activa ?? true,
  });
  const { nombre, tipo, valor, moneda, meses, planId, empiezaEl, terminaEl, publica, activa } = datos;
  const plan = planes.find(({ id }) => id === planId);
  // Un monto se resta en su moneda: no sirve para un plan que se cobra en la otra.
  const otraMoneda = tipo === 'MONTO' && plan && plan.moneda !== moneda;
  const sinVerse = publica && !planes.some((uno) => uno.publico && uno.activo && (!planId || uno.id === planId) && (tipo !== 'MONTO' || uno.moneda === moneda));

  const enviar = async () => {
    const peticion = {
      nombre: nombre.trim(), tipo, valor: Number(valor), moneda: tipo === 'MONTO' ? moneda : null, meses: numeroONada(meses),
      planId: planId || null, empiezaEl: empiezaEl || null, terminaEl: terminaEl || null, publica, activa,
    };
    await (promocion ? plataformaApi.editarPromocion(promocion.id, peticion) : plataformaApi.crearPromocion(peticion));
    onHecho(promocion ? 'Promoción guardada.' : `Promoción creada: ${peticion.nombre}.`);
  };

  return (
    <Dialogo titulo={promocion ? `Editar ${promocion.nombre}` : 'Crear promoción'} textoEnviar={promocion ? 'Guardar promoción' : 'Crear promoción'} onEnviar={enviar} onCerrar={onCerrar}>
      <Campo etiqueta="Nombre"><Entrada required maxLength={60} pattern=".*\S.*" title="Escribe el nombre de la promoción." value={nombre} onValor={(nuevo) => poner({ nombre: nuevo })} data-foco-inicial /></Campo>
      <CamposDescuento datos={datos} poner={poner} eligeMoneda />
      <Campo etiqueta="Para qué plan">
        <select value={planId} onChange={(evento) => poner({ planId: evento.target.value })} className="pf-entrada">
          <option value="">Cualquiera</option>
          {planes.map(({ id, nombre: nombrePlan }) => <option key={id} value={id}>{nombrePlan}</option>)}
        </select>
      </Campo>
      <div className="pf-dos">
        <Campo etiqueta="Se ofrece desde (opcional)"><Entrada type="date" value={empiezaEl} onValor={(dia) => poner({ empiezaEl: dia })} /></Campo>
        <Campo etiqueta="Se ofrece hasta (opcional)"><Entrada type="date" min={empiezaEl || undefined} value={terminaEl} onValor={(dia) => poner({ terminaEl: dia })} /></Campo>
      </div>
      {Number(valor) > 0 && (
        <p aria-live="polite">
          {describirDescuento({ tipo, valor, meses: Number(meses) }, moneda)}.
          {plan && !otraMoneda && ` En el plan ${plan.nombre}, ${formatearMoneda(conDescuento(plan.precio, { tipo, valor }), plan.moneda)} en vez de ${formatearMoneda(plan.precio, plan.moneda)}.`}
        </p>
      )}
      {otraMoneda && <p role="status" className="pf-aviso">El plan {plan.nombre} se cobra en otra moneda: así no se le puede aplicar.</p>}
      <Casilla marcada={publica} onCambio={(poner1) => poner({ publica: poner1 })} titulo="Anunciarla en la página principal"
        detalle="Sale junto al precio de cada plan público. Si hay varias, se enseña la que más rebaja." />
      {sinVerse && <p role="status" className="pf-aviso">Ningún plan público puede llevarla: no se verá en la página principal.</p>}
      <Casilla marcada={activa} onCambio={(poner1) => poner({ activa: poner1 })} titulo="Se ofrece" detalle="Si la quitas, no se puede dar a más clientes. Quien la tiene la conserva." />
      {promocion?.gimnasios > 0 && (
        <p className="pf-nota">La {promocion.gimnasios === 1 ? 'tiene' : 'tienen'} {plural(promocion.gimnasios, 'cliente', 'clientes')}. Lo que cambies aquí no les cambia el descuento que ya se les dio.</p>
      )}
    </Dialogo>
  );
};

export const EliminarPromocion = ({ promocion, onHecho, onCerrar }) => {
  const enviar = async () => {
    await plataformaApi.eliminarPromocion(promocion.id);
    onHecho(`Promoción eliminada: ${promocion.nombre}.`);
  };
  return (
    <Dialogo titulo={`¿Eliminar ${promocion.nombre}?`} textoEnviar="Sí, eliminar" textoEnviando="Eliminando…" peligro onEnviar={enviar} onCerrar={onCerrar}>
      <p>
        Deja de ofrecerse y no se puede deshacer.
        {promocion.gimnasios > 0 && ` ${plural(promocion.gimnasios, 'cliente que ya la tiene conserva', 'clientes que ya la tienen conservan')} su descuento.`}
      </p>
    </Dialogo>
  );
};

const ESPECIAL = 'especial';

/** Le da a un cliente una promoción o un descuento que es solo suyo. */
export const PonerDescuento = ({ gimnasio, onHecho, onCerrar }) => {
  const { total, subtotal = total, monedaCobro, descuento, proximoCobro, estado } = gimnasio.suscripcion;
  const [promociones, setPromociones] = useState(null);
  const [error, setError] = useState(false);
  const [elegida, setElegida] = useState(null);
  const [especial, poner] = useCampos({ nombre: '', tipo: 'PORCENTAJE', valor: '', meses: '' });

  const pedir = useCallback(() => plataformaApi.promociones().then((lista) => { setPromociones(lista); setError(false); }).catch(() => setError(true)), []);
  useEffect(() => { void pedir(); }, [pedir]);

  const disponibles = promociones?.filter((promocion) => promocionSirve(promocion, { planId: gimnasio.plan?.id, moneda: monedaCobro })) || [];
  const valorElegido = elegida ?? disponibles[0]?.id ?? ESPECIAL;
  const promocion = disponibles.find(({ id }) => id === valorElegido);
  const nuevo = promocion || { ...especial, meses: numeroONada(especial.meses) };
  const cuentanDesde = proximoCobro && !['SIN_COBRO', 'SUSPENDIDO_POR_PAGO'].includes(estado) ? `desde el ${fechaDia(proximoCobro)}, cuando termina lo que ya pagó` : 'desde hoy';

  const enviar = async () => {
    await plataformaApi.ponerDescuento(gimnasio.id, promocion
      ? { promocionId: promocion.id }
      : { nombre: especial.nombre.trim(), tipo: especial.tipo, valor: Number(especial.valor), meses: nuevo.meses });
    onHecho('Descuento guardado.');
  };

  return (
    <Dialogo titulo={`Descuento de ${gimnasio.nombre}`} textoEnviar="Guardar descuento" deshabilitado={!promociones} onEnviar={enviar} onCerrar={onCerrar}>
      {error && <p role="alert" className="pf-error">No se pudieron cargar las promociones. <button type="button" onClick={pedir} className="pf-enlace">Reintentar</button></p>}
      {!promociones && !error && <p role="status" className="pf-suave">Cargando promociones…</p>}
      {promociones && (
        <>
          <Campo etiqueta="Promoción">
            <select value={valorElegido} onChange={(evento) => setElegida(evento.target.value)} className="pf-entrada" data-foco-inicial>
              {disponibles.map((una) => <option key={una.id} value={una.id}>{una.nombre}: {describirDescuento(una, monedaCobro)}</option>)}
              <option value={ESPECIAL}>Un descuento solo para este cliente</option>
            </select>
          </Campo>
          {disponibles.length === 0 && (
            <p className="pf-nota">Ninguna promoción de hoy sirve para su plan y su moneda. <Link to="/plataforma/promociones" className="pf-enlace">Ver promociones</Link></p>
          )}
          {!promocion && (
            <>
              <Campo etiqueta="Nombre del descuento"><Entrada required maxLength={60} pattern=".*\S.*" title="Escribe un nombre para reconocerlo." value={especial.nombre} onValor={(nombre) => poner({ nombre })} /></Campo>
              <CamposDescuento datos={especial} poner={poner} />
            </>
          )}
          {Number(nuevo.valor) > 0 && (
            <p aria-live="polite">
              Pagará <strong className="pf-cifra">{formatearMoneda(conDescuento(subtotal, nuevo), monedaCobro)}</strong> al mes en vez de {formatearMoneda(subtotal, monedaCobro)}.
              {nuevo.meses && ` ${plural(nuevo.meses, 'mes', 'meses')} ${cuentanDesde}.`}
            </p>
          )}
          {!(subtotal > 0) && <p role="status" className="pf-aviso">Todavía no tiene precio: el descuento se nota cuando se lo pongas.</p>}
          {descuento && <p className="pf-nota">Reemplaza a «{descuento.nombre}», que tiene ahora.</p>}
        </>
      )}
    </Dialogo>
  );
};

export const QuitarDescuento = ({ gimnasio, onHecho, onCerrar }) => {
  const { subtotal, descuento, monedaCobro } = gimnasio.suscripcion;
  const enviar = async () => {
    await plataformaApi.quitarDescuento(gimnasio.id);
    onHecho('Descuento quitado.');
  };
  return (
    <Dialogo titulo={`¿Quitar «${descuento.nombre}»?`} textoEnviar="Sí, quitar" textoEnviando="Quitando…" peligro onEnviar={enviar} onCerrar={onCerrar}>
      <p>{gimnasio.nombre} vuelve a pagar {formatearMoneda(subtotal, monedaCobro)} al mes. Los pagos ya registrados no cambian.</p>
    </Dialogo>
  );
};
