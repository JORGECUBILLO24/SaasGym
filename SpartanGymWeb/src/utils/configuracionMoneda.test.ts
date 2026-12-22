import { describe, expect, it } from 'vitest';
import { MONEDAS_DISPONIBLES, formatearMoneda } from './configuracionApp';

describe('formato de moneda del gimnasio', () => {
  it('solo ofrece NIO y USD', () => {
    expect(MONEDAS_DISPONIBLES.map((moneda) => moneda.codigo)).toEqual(['NIO', 'USD']);
  });

  it('usa C$ y US$ con dos decimales y separador de miles', () => {
    expect(formatearMoneda(1234.5, 'NIO')).toBe('C$ 1,234.50');
    expect(formatearMoneda(1234.5, 'USD')).toBe('US$ 1,234.50');
  });
});
