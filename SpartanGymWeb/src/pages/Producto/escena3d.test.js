import { describe, expect, it } from 'vitest';
import { ubicar } from './escena3d';

describe('ubicar', () => {
  it('se queda en su parada hasta que la siguiente asoma por abajo', () => {
    expect(ubicar([0.4, 1.2])).toMatchObject({ desde: -1, hacia: 0, avance: 1 });
  });

  it('entre dos paradas cercanas vuela de una a la otra', () => {
    const { desde, hacia, avance } = ubicar([0, 0.9]);
    expect([desde, hacia]).toEqual([0, 1]);
    expect(avance).toBeCloseTo(0.5);
    expect(ubicar([-0.4, 0.5]).avance).toBe(1);
  });

  it('entre dos paradas lejanas no cruza el texto: entra por el borde', () => {
    expect(ubicar([-1, 0.9])).toMatchObject({ desde: -1, hacia: 1 });
  });
});
