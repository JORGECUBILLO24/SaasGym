import { render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import Notificaciones from './Notificaciones';

vi.mock('../../../services/api', () => ({
  operacionApi: {
    notificaciones: vi.fn(() => Promise.resolve([
      { id: 'n1', tipo: 'Global', titulo: 'Aviso de prueba', mensaje: 'Texto inventado', leida: false, fechaCreacion: '2026-12-01T10:00:00' },
    ])),
  },
}));

it('no muestra un canal, porque la API no lo envía', async () => {
  render(<Notificaciones />);

  expect(await screen.findByText('Aviso de prueba')).toBeInTheDocument();
  expect(screen.getByText('Global')).toBeInTheDocument();
  expect(screen.queryByText(/^(App|Correo)$/)).not.toBeInTheDocument();
});
