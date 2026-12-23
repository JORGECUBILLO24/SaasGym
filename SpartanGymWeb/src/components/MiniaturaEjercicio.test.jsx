import { fireEvent, render } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import MiniaturaEjercicio from './MiniaturaEjercicio';

const imagen = (contenedor) => contenedor.querySelector('img');
const icono = (contenedor) => contenedor.querySelector('.is-icon svg');

describe('MiniaturaEjercicio', () => {
  it('muestra la animación que sirve la API', () => {
    const { container } = render(<MiniaturaEjercicio ejercicio={{ gifUrl: '/animaciones/0025.webp' }} />);
    expect(imagen(container).getAttribute('src')).toMatch(/\/animaciones\/0025\.webp$/);
    expect(icono(container)).toBeNull();
  });

  it('muestra un icono si el ejercicio no tiene animación o si no carga', () => {
    const { container, rerender } = render(<MiniaturaEjercicio ejercicio={{ gifUrl: null }} />);
    expect(imagen(container)).toBeNull();
    expect(icono(container)).not.toBeNull();

    rerender(<MiniaturaEjercicio ejercicio={{ gifUrl: '/animaciones/0001.webp' }} />);
    fireEvent.error(imagen(container));
    expect(icono(container)).not.toBeNull();
  });
});
