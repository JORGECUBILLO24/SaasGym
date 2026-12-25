import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import InicioSegunPuesto from '../pages/Admin/sub_pages/InicioSegunPuesto';
import { ModulosProvider, SIN_PUESTO, usePermisos } from './ModulosContext';

const mocks = vi.hoisted(() => ({ mio: vi.fn() }));
vi.mock('../services/api', () => ({
  puestosApi: mocks,
  fiscalApi: { activa: () => Promise.resolve({ activa: false }) },
  suscripcionApi: { modulos: () => Promise.resolve({ modulos: null }) },
}));

const Ver = () => {
  const { puede } = usePermisos();
  return <p>{['CAJA', 'FINANZAS', SIN_PUESTO, ['FINANZAS', 'CAJA'], undefined].map((p) => (puede(p) ? 'sí' : 'no')).join(' ')}</p>;
};
const inicio = () => render(
  <MemoryRouter><ModulosProvider><Routes><Route element={<InicioSegunPuesto />}><Route index element={<p>Cifras</p>} /></Route></Routes></ModulosProvider></MemoryRouter>,
);

describe('permisos del puesto', () => {
  beforeEach(() => { mocks.mio.mockResolvedValue({ todo: false, puesto: 'Cajera', permisos: ['CAJA'] }); });

  it('solo deja lo del puesto', async () => {
    render(<ModulosProvider><Ver /></ModulosProvider>);
    expect(await screen.findByText('sí no no sí sí')).toBeInTheDocument();
  });

  it('sin puesto, o si no se pudo saber, no esconde nada', async () => {
    mocks.mio.mockResolvedValue({ todo: true, puesto: null, permisos: [] });
    const { unmount } = render(<ModulosProvider><Ver /></ModulosProvider>);
    await waitFor(() => expect(mocks.mio).toHaveBeenCalled());
    expect(screen.getByText('sí sí sí sí sí')).toBeInTheDocument();
    unmount();
    mocks.mio.mockRejectedValue(new Error('sin conexión'));
    inicio();
    expect(await screen.findByText('Cifras')).toBeInTheDocument();
  });

  it('quien no ve los reportes no llega a las cifras del inicio', async () => {
    inicio();
    expect(await screen.findByRole('heading', { name: 'Cajera' })).toBeInTheDocument();
    expect(screen.queryByText('Cifras')).not.toBeInTheDocument();
  });
});
