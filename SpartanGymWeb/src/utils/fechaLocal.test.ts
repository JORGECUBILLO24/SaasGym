import { describe, expect, it } from 'vitest';
import { fechaDia, haceCuanto, hoyLocal } from './fechaLocal';

describe('fechas sin hora', () => {
  it('«2027-03-15» es el 15, no el 14 de Managua', () => {
    expect(fechaDia('2027-03-15')).toMatch(/^15 mar\.? 2027$/);
    expect(fechaDia(null)).toBe('');
    expect(fechaDia('mañana')).toBe('');
  });

  it('hoy es el día de Managua, no el de UTC', () => {
    expect(hoyLocal(new Date('2027-03-15T05:59:00Z'))).toBe('2027-03-14');
    expect(hoyLocal(new Date('2027-03-15T06:00:00Z'))).toBe('2027-03-15');
  });
});

describe('hace cuánto', () => {
  const ahora = new Date('2027-03-15T18:00:00Z'); // mediodía en Managua

  it.each([
    ['2027-03-15T17:59:40Z', 'hace un momento'],
    ['2027-03-15T18:05:00Z', 'hace un momento'], // el reloj del equipo va atrasado
    ['2027-03-15T17:20:00Z', 'hace 40 minutos'],
    ['2027-03-15T15:00:00Z', 'hace 3 horas'],
    ['2027-03-15T05:30:00Z', 'ayer'], // 11:30 de la noche del 14
    ['2027-03-13T18:00:00Z', 'hace 2 días'],
    ['2027-03-05T18:00:00Z', 'hace 10 días'],
    ['2027-02-10T18:00:00Z', 'hace 1 mes'],
    ['2027-01-10T18:00:00Z', 'hace 2 meses'],
    ['2025-01-10T18:00:00Z', 'hace 2 años'],
  ])('%s → %s', (fecha, texto) => {
    expect(haceCuanto(fecha, ahora)).toBe(texto);
  });

  it('sin fecha no inventa nada', () => {
    expect(haceCuanto(null, ahora)).toBe('');
  });
});
