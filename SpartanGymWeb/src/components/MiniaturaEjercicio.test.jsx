import { fireEvent, render } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import MiniaturaEjercicio from './MiniaturaEjercicio';

const imagen = (contenedor) => contenedor.querySelector('img');
const icono = (contenedor) => contenedor.querySelector('.is-icon svg');

describe('MiniaturaEjercicio', () => {
  it('en las listas usa la imagen quieta, que pesa mucho menos que la animación', () => {
    const { container } = render(<MiniaturaEjercicio ejercicio={{ gifUrl: '/animaciones/0025.webp' }} />);
    expect(imagen(container).getAttribute('src')).toMatch(/\/animaciones\/fijas\/0025\.webp$/);
  });

  it('mientras carga muestra un icono, y la imagen solo cuando llegó', () => {
    const { container } = render(<MiniaturaEjercicio ejercicio={{ gifUrl: '/animaciones/0025.webp' }} />);
    expect(icono(container)).not.toBeNull();
    fireEvent.load(imagen(container));
    expect(icono(container)).toBeNull();
  });

  it('muestra un icono si el ejercicio no tiene animación o si no carga', () => {
    const { container, rerender } = render(<MiniaturaEjercicio ejercicio={{ gifUrl: null }} />);
    expect(imagen(container)).toBeNull();
    expect(icono(container)).not.toBeNull();

    rerender(<MiniaturaEjercicio ejercicio={{ gifUrl: '/animaciones/0001.webp' }} />);
    fireEvent.error(imagen(container));
    expect(imagen(container)).toBeNull();
    expect(icono(container)).not.toBeNull();
  });
});
