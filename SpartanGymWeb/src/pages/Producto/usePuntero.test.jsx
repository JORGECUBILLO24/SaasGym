import { fireEvent, render, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import usePuntero from './usePuntero';

const Prueba = () => {
  usePuntero();
  return <section data-puntero=""><p>dentro</p></section>;
};
const conRaton = (matches) => vi.stubGlobal('matchMedia', () => ({ matches }));

describe('usePuntero', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('dice a la sección dónde está el ratón', async () => {
    conRaton(true);
    const { container, getByText } = render(<Prueba />);
    fireEvent(getByText('dentro'), new MouseEvent('pointermove', { bubbles: true, clientX: window.innerWidth, clientY: 0 }));
    const { style } = container.querySelector('section');
    await waitFor(() => expect(style.getPropertyValue('--px')).toBe('1.000'));
    expect(style.getPropertyValue('--py')).toBe('-1.000');
  });

  it('con dedo o con menos movimiento no escucha nada', () => {
    conRaton(false);
    const escuchar = vi.spyOn(window, 'addEventListener');
    render(<Prueba />);
    expect(escuchar.mock.calls.map(([tipo]) => tipo)).not.toContain('pointermove');
    escuchar.mockRestore();
  });
});
