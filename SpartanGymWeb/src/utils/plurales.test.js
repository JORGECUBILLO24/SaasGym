import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { plural } from './textos';

const RAIZ = path.resolve('src');
const fuentes = (carpeta) => fs.readdirSync(carpeta, { withFileTypes: true }).flatMap((entrada) => {
  const ruta = path.join(carpeta, entrada.name);
  if (entrada.isDirectory()) return fuentes(ruta);
  return /\.(jsx?|tsx?)$/.test(ruta) && !ruta.includes('.test.') ? [ruta] : [];
});

describe('plurales', () => {
  it('con uno va en singular', () => {
    expect(plural(1, 'plan', 'planes')).toBe('1 plan');
    expect(plural(0, 'plan', 'planes')).toBe('0 planes');
    expect(plural(2, 'socio activo', 'socios activos')).toBe('2 socios activos');
  });

  it('ninguna pantalla pega un plural fijo detrás de una cantidad', () => {
    const fijos = /\}\s+(días|planes|socios|meses|sucursales|facturas|resultados|productos|ejercicios|notificaciones)\b(?!=)/;
    const malos = fuentes(RAIZ).flatMap((ruta) => fs.readFileSync(ruta, 'utf8').split('\n')
      .flatMap((linea, i) => (fijos.test(linea) && !/^\s*(import|export \{|\/\/|\*)/.test(linea) ? [`${path.relative(RAIZ, ruta)}:${i + 1}`] : [])));
    expect(malos).toEqual([]);
  });
});
