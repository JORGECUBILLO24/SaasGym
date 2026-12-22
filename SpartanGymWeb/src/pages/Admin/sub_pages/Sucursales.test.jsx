import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Sucursales from './Sucursales';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(),
  marcarPrincipal: vi.fn(),
  eliminar: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => `/imagenes/${nombre}`,
  sucursalesApi: {
    listar: mocks.listar,
    marcarPrincipal: mocks.marcarPrincipal,
    eliminar: mocks.eliminar,
    crear: vi.fn(),
  },
}));

const sucursal = (id, nombre, principal) => ({
  id, nombre, principal, ubicacion: 'Managua', capacidad: 100, estado: 'Operativa',
  horarioApertura: '06:00 AM', horarioCierre: '10:00 PM', diasAtencion: 'LU,MA,MI,JU,VI',
});

describe('sucursal principal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.listar.mockResolvedValue([sucursal('s1', 'Central', true), sucursal('s2', 'Norte', false)]);
    mocks.marcarPrincipal.mockResolvedValue({});
  });

  it('la principal no tiene botón de eliminar ni de hacer principal', async () => {
    render(<Sucursales />);
    await screen.findByText('Central');

    expect(screen.queryByRole('button', { name: 'Eliminar Central' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Hacer principal Central' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Eliminar Norte' })).toBeInTheDocument();
  });

  it('cada sucursal muestra los días que abre', async () => {
    render(<Sucursales />);
    await screen.findByText('Central');
    expect(screen.getAllByText('Lunes a viernes')).toHaveLength(2);
  });

  it('«Hacer principal» llama a la API y recarga la lista', async () => {
    render(<Sucursales />);
    fireEvent.click(await screen.findByRole('button', { name: 'Hacer principal Norte' }));

    await waitFor(() => expect(mocks.marcarPrincipal).toHaveBeenCalledWith('s2'));
    await waitFor(() => expect(mocks.listar).toHaveBeenCalledTimes(2));
  });

  it('pregunta antes de eliminar', async () => {
    mocks.eliminar.mockResolvedValue({});
    render(<Sucursales />);
    fireEvent.click(await screen.findByRole('button', { name: 'Eliminar Norte' }));
    expect(mocks.eliminar).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Eliminar' }));
    await waitFor(() => expect(mocks.eliminar).toHaveBeenCalledWith('s2'));
    expect(await screen.findByText('Sucursal Norte eliminada.')).toBeInTheDocument();
  });
});
