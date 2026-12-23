import { act, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import Portada from './Portada';

const mostrar = () => render(<MemoryRouter><Portada contacto={{ correo: '', whatsapp: '' }} /></MemoryRouter>).container;
const enEspera = (container) => container.querySelectorAll('[data-aparece="espera"]').length;
let avisar;

/** Un navegador con observador; `movimiento` es lo que la persona pidió y `alto`, dónde está cada bloque. */
const navegador = ({ movimiento, arriba = 5000 }) => {
  vi.stubGlobal('IntersectionObserver', class {
    constructor(funcion, opciones) { if (opciones?.rootMargin) avisar = (entradas) => funcion(entradas); }
    observe() {} unobserve() {} disconnect() {}
  });
  vi.stubGlobal('matchMedia', (consulta) => ({
    matches: consulta === '(prefers-reduced-motion: no-preference)' ? movimiento : !movimiento && consulta.includes('reduce)'),
    addEventListener() {}, removeEventListener() {},
  }));
  vi.spyOn(Element.prototype, 'getBoundingClientRect').mockReturnValue({ top: arriba, bottom: arriba + 100 });
};

describe('las secciones de la portada aparecen al bajar', () => {
  beforeEach(() => { avisar = undefined; });
  afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); });

  it('sin observador, con menos movimiento o ya en pantalla, nada se oculta', () => {
    const vista = mostrar();
    expect(vista.querySelectorAll('[data-aparece]').length).toBeGreaterThan(5);
    expect(enEspera(vista)).toBe(0);
    navegador({ movimiento: false });
    expect(enEspera(mostrar())).toBe(0);
    navegador({ movimiento: true, arriba: 100 });
    expect(enEspera(mostrar())).toBe(0);
  });

  it('cada bloque espera abajo y se muestra una sola vez', () => {
    navegador({ movimiento: true });
    const vista = mostrar();
    const total = enEspera(vista);
    expect(total).toBeGreaterThan(5);
    expect(screen.getByRole('heading', { level: 1 }).closest('[data-aparece]')).toBeNull();
    const target = vista.querySelector('[data-aparece="espera"]');
    act(() => avisar([{ isIntersecting: true, target }]));
    act(() => avisar([{ isIntersecting: false, target }]));
    expect(target).toHaveAttribute('data-aparece', 'lista');
    expect(enEspera(vista)).toBe(total - 1);
  });
});
