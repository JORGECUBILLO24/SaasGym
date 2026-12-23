import { render, screen } from '@testing-library/react';
import { Package } from 'lucide-react';
import { expect, it } from 'vitest';
import TarjetaMetrica from './TarjetaMetrica';

it('en el celular el número va más chico y sin icono, para que un monto quepa entero', () => {
  const { container } = render(<TarjetaMetrica titulo="Valor del Inventario" valor="C$ 125,000.00" icono={Package} />);

  expect(screen.getByText('C$ 125,000.00')).toHaveClass('text-lg', 'sm:text-3xl');
  expect(container.querySelector('[aria-hidden="true"]')).toHaveClass('hidden', 'sm:block');
});
