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

  it('en los negativos el signo va delante del símbolo', () => {
    expect(formatearMoneda(-165, 'USD')).toBe('- US$ 165.00');
    expect(formatearMoneda(-1234.5, 'NIO')).toBe('- C$ 1,234.50');
    expect(formatearMoneda('-0.5', 'USD')).toBe('- US$ 0.50');
    expect(formatearMoneda(-0.005, 'USD')).toBe('- US$ 0.01');
  });

  it('lo que redondea a cero no lleva signo', () => {
    expect(formatearMoneda(-0.001, 'USD')).toBe('US$ 0.00');
    expect(formatearMoneda(-0, 'NIO')).toBe('C$ 0.00');
    expect(formatearMoneda(0.1 + 0.2 - 0.3 - 1e-16, 'NIO')).toBe('C$ 0.00');
  });
});
