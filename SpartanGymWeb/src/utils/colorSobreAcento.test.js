import fs from 'node:fs';
import path from 'node:path';
import { beforeEach, describe, expect, it } from 'vitest';
import { aplicarApariencia } from './configuracionApp';

const sobre = () => document.documentElement.style.getPropertyValue('--accent-sobre');
const temaInicial = fs.readFileSync(path.resolve('public/tema-inicial.js'), 'utf8');

/** El script corre suelto antes de pintar, igual que en index.html. */
const antesDePintar = (accentColor) => {
  window.localStorage.setItem('saasGym.settings', JSON.stringify({ accentColor }));
  new Function(temaInicial)();
};

describe('el texto sobre el color del gimnasio', () => {
  beforeEach(() => document.documentElement.removeAttribute('style'));

  it.each([
    ['#ffeb3b', '#000000'], ['#ffffff', '#000000'], ['#f97316', '#000000'],
    ['#1f5cb8', '#ffffff'], ['#dc2626', '#ffffff'], ['#000000', '#ffffff'],
  ])('sobre %s se lee %s, al cambiar la marca y antes del primer pintado', (color, texto) => {
    aplicarApariencia({ accentColor: color });
    expect(sobre()).toBe(texto);
    document.documentElement.removeAttribute('style');
    antesDePintar(color);
    expect(sobre()).toBe(texto);
  });
});
