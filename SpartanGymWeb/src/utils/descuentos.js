import { plural } from './textos';

import { formatearMoneda } from './configuracionApp';
import { hoyLocal } from './fechaLocal';

const centavos = (monto) => Math.round((Number(monto || 0) + Number.EPSILON) * 100) / 100;

/** «20 %» o «US$ 5.00» */
export const cuantoDescuenta = ({ tipo, valor }, moneda) => (tipo === 'PORCENTAJE' ? `${Number(valor)} %` : formatearMoneda(valor, moneda));

/** Lo que queda pagando. Un monto nunca deja el precio bajo cero. */
export const conDescuento = (precio, { tipo, valor }) => {
  const rebaja = tipo === 'PORCENTAJE' ? centavos((Number(precio) * Number(valor)) / 100) : Number(valor);
  return Math.max(0, centavos(precio - rebaja));
};

/** «el primer mes», «los primeros 3 meses» o vacío si no termina. */
export const primerosMeses = (meses) => {
  if (!meses) return '';
  return meses === 1 ? 'el primer mes' : `los primeros ${plural(meses, 'mes', 'meses')}`;
};

/** El mismo día, `meses` después; si ese mes es más corto, su último día. Fechas como «2027-01-31». */
const sumarMeses = (dia, meses) => {
  const [anio, mes, numero] = dia.split('-').map(Number);
  const ultimo = new Date(Date.UTC(anio, mes - 1 + meses + 1, 0)).getUTCDate();
  return new Date(Date.UTC(anio, mes - 1 + meses, Math.min(numero, ultimo))).toISOString().slice(0, 10);
};

/**
 * Lo que toca cobrar por varios meses juntos. Los que empiezan cuando el descuento ya terminó van a
 * precio completo.
 */
export const precioPorMeses = ({ total, subtotal, descuento, estado, proximoCobro }, meses, hoy = hoyLocal()) => {
  if (!descuento?.hasta) return centavos(total * meses);
  const desde = !proximoCobro || ['SIN_COBRO', 'SUSPENDIDO_POR_PAGO'].includes(estado) ? hoy : proximoCobro;
  let conRebaja = 0;
  while (conRebaja < meses && sumarMeses(desde, conRebaja) < descuento.hasta) conRebaja += 1;
  return centavos(total * conRebaja + subtotal * (meses - conRebaja));
};

/** Si hoy se le puede dar esta promoción a un cliente: está vigente, es de su plan y de su moneda. */
export const promocionSirve = (promocion, { planId, moneda }, hoy = hoyLocal()) => estadoPromocion(promocion, hoy) === 'VIGENTE'
  && (!promocion.planId || promocion.planId === planId)
  && (!promocion.moneda || promocion.moneda === moneda);

export const estadoPromocion = ({ activa, empiezaEl, terminaEl }, hoy = hoyLocal()) => {
  if (!activa) return 'RETIRADA';
  if (terminaEl && terminaEl < hoy) return 'TERMINADA';
  return empiezaEl && empiezaEl > hoy ? 'FUTURA' : 'VIGENTE';
};
