import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import FondoVideo from './FondoVideo';

let observadores;
const enMarcha = new Set();

const mover = (video, isIntersecting) => act(() => observadores.get(video)([{ isIntersecting }]));
const abrir = (cumple = true) => {
  vi.stubGlobal('matchMedia', () => ({ matches: cumple, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
  return render(<><FondoVideo src="/uno.mp4" foto="/uno.webp" /><FondoVideo src="/dos.mp4" foto="/dos.webp" alLlegar /></>);
};

describe('video de fondo', () => {
  beforeEach(() => {
    observadores = new Map();
    enMarcha.clear();
    vi.stubGlobal('IntersectionObserver', class {
      constructor(avisar) { this.avisar = avisar; }
      observe(video) { observadores.set(video, this.avisar); }
      disconnect() {}
    });
    vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(function play() { enMarcha.add(this); return Promise.resolve(); });
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(function pause() { enMarcha.delete(this); });
  });
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('se detiene al salir de la pantalla y nunca se mueven dos a la vez', () => {
    const { container } = abrir();
    const [uno, dos] = container.querySelectorAll('video');
    expect([uno.muted, dos.muted]).toEqual([true, true]);
    mover(uno, true);
    mover(dos, true);
    expect([...enMarcha]).toEqual([uno]);
    mover(uno, false);
    expect([...enMarcha]).toEqual([dos]);
    mover(dos, false);
    expect(enMarcha.size).toBe(0);
  });

  it('se puede pausar y volver a poner en marcha', () => {
    const { container } = abrir();
    const [uno] = container.querySelectorAll('video');
    mover(uno, true);
    fireEvent.click(screen.getAllByRole('button', { name: 'Pausar el video de fondo' })[0]);
    expect(enMarcha.size).toBe(0);
    fireEvent.click(screen.getByRole('button', { name: 'Reproducir el video de fondo' }));
    mover(uno, true);
    expect([...enMarcha]).toEqual([uno]);
  });

  it('en celular o con menos movimiento queda la foto, sin video ni botón', () => {
    const { container } = abrir(false);
    expect(container.querySelectorAll('video')).toHaveLength(0);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(container.querySelectorAll('img')).toHaveLength(2);
  });
});
