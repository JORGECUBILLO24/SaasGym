import { describe, expect, it } from 'vitest';
import { enAlerta, existenciaDe, productosEnAlerta } from './alertaStock';

describe('alerta de stock', () => {
  it('avisa con 5 unidades o menos', () => {
    expect(enAlerta({ stock: 5, unidad: 'unidad' })).toBe(true);
    expect(enAlerta({ stock: 6, unidad: 'unidad' })).toBe(false);
  });

  it('en gramos o mililitros el umbral es 500, no 5', () => {
    expect(enAlerta({ stock: 200, unidad: 'g' })).toBe(true);
    expect(enAlerta({ stock: 2270, unidad: 'g' })).toBe(false);
    expect(enAlerta({ stock: 450, unidad: 'ml' })).toBe(true);
  });

  it('en un preparado manda lo que alcanza a prepararse, no su stock propio', () => {
    expect(existenciaDe({ stock: 0, disponible: 12 })).toBe(12);
    expect(enAlerta({ stock: 0, disponible: 12 })).toBe(false);
  });

  it('ordena primero lo más urgente según su propia unidad', () => {
    const lista = productosEnAlerta([
      { nombre: 'Proteína', stock: 400, unidad: 'g' },
      { nombre: 'Agua', stock: 1, unidad: 'unidad' },
      { nombre: 'Barra', stock: 20, unidad: 'unidad' },
    ]);
    expect(lista.map((p) => p.nombre)).toEqual(['Agua', 'Proteína']);
  });
});
