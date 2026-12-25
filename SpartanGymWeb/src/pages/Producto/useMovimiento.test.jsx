import { render } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MOVIMIENTOS } from './movimientos';
import useMovimiento, { limites } from './useMovimiento';

const Pagina = () => {
  useMovimiento();
  return <div className="pg"><section className="pg-peso"><ul><li>Socios</li><li>Cobros</li></ul></section></div>;
};

const montar = (menosMovimiento) => {
  const animacion = { pause: vi.fn(), cancel: vi.fn(), currentTime: 0 };
  Element.prototype.animate = vi.fn(() => animacion);
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} });
  vi.stubGlobal('matchMedia', (consulta) => ({
    matches: consulta.includes('reduce') ? menosMovimiento : true, addEventListener: vi.fn(), removeEventListener: vi.fn(),
  }));
  return { animacion, ...render(<Pagina />) };
};

describe('useMovimiento', () => {
  afterEach(() => {
    delete Element.prototype.animate;
    vi.unstubAllGlobals();
  });

  it('ata cada pieza al desplazamiento y al salir deja todo como estaba', () => {
    const { animacion, container, unmount } = montar(false);
    const raiz = container.querySelector('.pg');
    expect(raiz).toHaveAttribute('data-movimiento');
    expect(Element.prototype.animate).toHaveBeenCalled();
    expect(animacion.pause).toHaveBeenCalledTimes(Element.prototype.animate.mock.calls.length);
    unmount();
    expect(animacion.cancel).toHaveBeenCalledTimes(animacion.pause.mock.calls.length);
    expect(raiz).not.toHaveAttribute('data-movimiento');
  });

  it('con menos movimiento no anima nada', () => {
    const { container } = montar(true);
    expect(container.querySelector('.pg')).not.toHaveAttribute('data-movimiento');
    expect(Element.prototype.animate).not.toHaveBeenCalled();
  });

  it('cada tramo empieza y termina donde dice', () => {
    expect(limites('entra', 2000, 900, 800)).toEqual([1200, 2000]);
    expect(limites('cruza', 2000, 900, 800)).toEqual([1200, 2900]);
    expect(limites('sale', 2000, 900, 800)).toEqual([2000, 2800]);
    expect(limites('fija', 2000, 2400, 800)).toEqual([2000, 3600]);
  });

  it('solo mueve lo que el navegador anima sin volver a acomodar la página', () => {
    const libres = ['transform', 'opacity', 'clipPath', 'offset', 'easing'];
    MOVIMIENTOS.forEach(({ que, cuadros }) => cuadros.forEach((cuadro) => (
      expect(Object.keys(cuadro).filter((clave) => !libres.includes(clave)), que).toEqual([])
    )));
  });
});
