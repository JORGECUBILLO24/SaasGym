import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Perfil from './Perfil';

const apiMocks = vi.hoisted(() => ({
  perfil: vi.fn(),
  listar: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  operacionApi: {
    perfil: apiMocks.perfil,
    actualizarFoto: vi.fn(),
  },
  personalApi: {
    listar: apiMocks.listar,
  },
}));

describe('perfil de recepción', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    apiMocks.perfil.mockResolvedValue({
      nombres: 'Ana',
      apellidos: 'Rojas',
      email: 'ana@spartangym.com',
      telefono: '8888-1234',
      rol: 'ROLE_RECEPCIONISTA',
      activo: true,
      gimnasio: 'Spartan Gym',
      sucursal: 'Sucursal Centro',
    });
    apiMocks.listar.mockResolvedValue([
      {
        id: 'recepcionista-1',
        nombres: 'Ana',
        apellidos: 'Rojas',
        email: 'ana@spartangym.com',
        rol: 'ROLE_RECEPCIONISTA',
        activo: true,
        sucursal: 'Sucursal Centro',
      },
    ]);
  });

  it('muestra el gimnasio y la sucursal de la API en vez de datos de relleno', async () => {
    render(<Perfil />);

    const ubicacion = await screen.findByText('Ubicacion');
    expect(within(ubicacion.parentElement.parentElement).getByText('Sucursal Centro')).toBeInTheDocument();
    expect(await screen.findAllByText('Spartan Gym')).not.toHaveLength(0);
    expect(screen.queryByText('Base de datos')).not.toBeInTheDocument();
  });
});
