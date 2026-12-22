import { describe, expect, it } from 'vitest';
import { resumirFinanzas } from './finanzas';

const BASE = ['Membresía', 'Servicios'];
const centavos = (valor) => Math.round(valor * 100);

// Generador con semilla: las mismas «al azar» en cada corrida.
const azar = (semilla) => () => {
  semilla = (semilla * 48271) % 2147483647;
  return semilla / 2147483647;
};

describe('resumen de finanzas', () => {
  it('la suma de las categorías es el balance neto, con cualquier mezcla', () => {
    const siguiente = azar(20261222);
    const elegir = (lista) => lista[Math.floor(siguiente() * lista.length)];
    const categorias = ['Membresía', 'Servicios', 'Venta de productos', 'Otra cosa', '', '  ', null, undefined];

    for (let ronda = 0; ronda < 200; ronda += 1) {
      const movimientos = Array.from({ length: Math.floor(siguiente() * 60) }, () => ({
        tipo: elegir(['ingreso', 'gasto', 'Gasto', 'otro', null]),
        monto: elegir([Math.floor(siguiente() * 1000000) / 100, 0.1, 0.07, null, '12.35']),
        categoria: elegir(categorias),
      }));
      const { ingresos, egresos, balance, porCategoria } = resumirFinanzas(movimientos, BASE);

      const suma = porCategoria.reduce((total, item) => total + centavos(item.balance), 0);
      expect(suma).toBe(centavos(balance));
      expect(centavos(ingresos) - centavos(egresos)).toBe(centavos(balance));
      expect(porCategoria.reduce((total, item) => total + item.movimientos, 0)).toBe(movimientos.length);
    }
  });

  it('suma en centavos: 0.10 + 0.20 - 0.30 es cero exacto', () => {
    const { balance, porCategoria } = resumirFinanzas([
      { tipo: 'ingreso', monto: 0.1, categoria: 'Membresía' },
      { tipo: 'ingreso', monto: 0.2, categoria: 'Membresía' },
      { tipo: 'gasto', monto: 0.3, categoria: 'Membresía' },
    ], BASE);

    expect(balance).toBe(0);
    expect(porCategoria[0].balance).toBe(0);
  });

  it('sin movimientos muestra las categorías de siempre en cero y no inventa otras', () => {
    expect(resumirFinanzas([], BASE).porCategoria).toEqual([
      { categoria: 'Membresía', balance: 0, movimientos: 0 },
      { categoria: 'Servicios', balance: 0, movimientos: 0 },
    ]);
  });
});
