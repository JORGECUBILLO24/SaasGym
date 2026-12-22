import { act, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import RecepcionistaLayout from './RecepcionistaLayout';

const mocks = vi.hoisted(() => ({
  notificaciones: vi.fn(),
  cerrarSesionServidor: vi.fn(),
}));

vi.mock('../../services/api', () => ({
  cerrarSesionServidor: mocks.cerrarSesionServidor,
  operacionApi: { notificaciones: mocks.notificaciones },
}));
vi.mock('../../utils/logosApp', () => ({ useLogosApp: () => ({ principal: '' }) }));
vi.mock('../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({}),
  obtenerNombreGimnasio: () => 'Iron Norte',
}));
vi.mock('../../components/ControlSesion', () => ({ default: () => null }));

const renderizar = (ruta = '/recepcion') => render(
  <MemoryRouter initialEntries={[ruta]}>
    <Routes>
      <Route path="/recepcion" element={<RecepcionistaLayout />}>
        <Route index element={<p>Inicio</p>} />
        <Route path="*" element={<p>Otra página</p>} />
      </Route>
    </Routes>
  </MemoryRouter>,
);

it.each([
  ['/recepcion/membresias/renovaciones', 'Membresías'], ['/recepcion/tienda/pedidos', 'Tienda'],
])('en %s queda marcado «%s»', async (ruta, nombre) => {
  mocks.notificaciones.mockResolvedValue([]);
  renderizar(ruta);
  await act(async () => { await Promise.resolve(); });
  const marcados = within(screen.getByRole('navigation')).getAllByRole('link', { current: 'page' })
      .filter((enlace) => !/ir al inicio/.test(enlace.getAttribute('aria-label') || '')); // el logo
  expect(marcados.map((enlace) => enlace.textContent.trim())).toEqual([nombre]);
});

describe('contador de notificaciones de recepción', () => {
  beforeEach(() => {
    mocks.notificaciones.mockReset();
    mocks.notificaciones.mockResolvedValue([]);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('cuenta solo avisos no leídos y actualiza cada 60 segundos', async () => {
    vi.useFakeTimers();
    mocks.notificaciones
      .mockResolvedValueOnce([{ id: '1', leida: false }, { id: '2', leida: true }])
      .mockResolvedValueOnce([{ id: '1', leida: true }]);

    renderizar();
    await act(async () => { await Promise.resolve(); });

    const enlace = within(screen.getByRole('navigation')).getByRole('link', { name: /Notificaciones/ });
    expect(within(enlace).getByLabelText('1 notificaciones sin leer')).toHaveTextContent('1');
    expect(mocks.notificaciones).toHaveBeenCalledTimes(1);

    await act(async () => {
      vi.advanceTimersByTime(60_000);
      await Promise.resolve();
    });

    expect(within(enlace).queryByLabelText(/notificaciones sin leer/)).not.toBeInTheDocument();
    expect(mocks.notificaciones).toHaveBeenCalledTimes(2);
  });
});
