import { describe, expect, it } from 'vitest';
import { conDescuento, estadoPromocion, precioPorMeses, primerosMeses, promocionSirve } from './descuentos';

const HOY = '2027-01-31';

describe('descuentos', () => {
  it('redondea al centavo y nunca baja de cero', () => {
    expect(conDescuento(33.33, { tipo: 'PORCENTAJE', valor: 15 })).toBe(28.33);
    expect(conDescuento(30, { tipo: 'MONTO', valor: 5 })).toBe(25);
    expect(conDescuento(30, { tipo: 'MONTO', valor: 50 })).toBe(0);
  });

  it('dice cuántos meses dura', () => {
    expect([null, 1, 3].map(primerosMeses)).toEqual(['', 'el primer mes', 'los primeros 3 meses']);
  });

  it.each([
    ['sin fin', { hasta: null }, 4, 40],
    ['tres meses, paga dos', { hasta: '2027-04-30' }, 2, 20],
    ['tres meses, paga cinco', { hasta: '2027-04-30' }, 5, 70],
  ])('varios meses: %s', (_, descuento, meses, monto) => {
    expect(precioPorMeses({ total: 10, subtotal: 20, descuento, estado: 'AL_DIA', proximoCobro: '2027-01-31' }, meses, HOY)).toBe(monto);
  });

  it('suspendido, los meses cuentan desde hoy; sin descuento, es el precio por los meses', () => {
    const suscripcion = { total: 10, subtotal: 20, descuento: { hasta: '2027-02-28' }, estado: 'SUSPENDIDO_POR_PAGO', proximoCobro: '2026-11-01' };
    expect(precioPorMeses(suscripcion, 2, HOY)).toBe(30);
    expect(precioPorMeses({ total: 11.15, estado: 'AL_DIA' }, 3, HOY)).toBe(33.45);
  });

  it('una promoción sirve si se ofrece hoy, es de su plan y de su moneda', () => {
    const promocion = { activa: true, empiezaEl: null, terminaEl: HOY, planId: null, moneda: null };
    expect(['2027-01-31', '2027-02-01'].map((dia) => estadoPromocion(promocion, dia))).toEqual(['VIGENTE', 'TERMINADA']);
    expect(estadoPromocion({ ...promocion, empiezaEl: HOY }, '2027-01-30')).toBe('FUTURA');
    const cliente = { planId: 'a', moneda: 'USD' };
    expect(promocionSirve(promocion, cliente, HOY)).toBe(true);
    [{ activa: false }, { planId: 'b' }, { moneda: 'NIO' }].forEach((cambio) => expect(promocionSirve({ ...promocion, ...cambio }, cliente, HOY)).toBe(false));
  });
});
