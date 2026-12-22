import { describe, expect, it } from 'vitest';
import { textoDescuentoRacha } from './FacturaMembresia';

const monto = (valor) => `C$ ${Number(valor).toFixed(2)}`;

describe('descuento por racha en la factura', () => {
  it('muestra el porcentaje, lo descontado y el precio del plan', () => {
    expect(textoDescuentoRacha({ descuento: 115, descuentoPorcentaje: 10, precioLista: 1150 }, monto))
      .toBe('10 %, - C$ 115.00 sobre C$ 1150.00');
  });

  it('sin descuento no agrega nada', () => {
    expect(textoDescuentoRacha({ total: 1150 }, monto)).toBeNull();
    expect(textoDescuentoRacha({ descuento: 0, precioLista: 1150 }, monto)).toBeNull();
  });
});
