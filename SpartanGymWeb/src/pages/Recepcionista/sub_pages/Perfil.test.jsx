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

    const ubicacion = await screen.findByText('Ubicación');
    expect(within(ubicacion.parentElement.parentElement).getByText('Sucursal Centro')).toBeInTheDocument();
    expect(await screen.findAllByText('Spartan Gym')).not.toHaveLength(0);
    expect(screen.queryByText('Base de datos')).not.toBeInTheDocument();
  });

  const recepcionista = (id, extra) => ({
    id, nombres: id, apellidos: 'Demo', email: `${id}@ejemplo.com`, rol: 'ROLE_RECEPCIONISTA', activo: true, ...extra,
  });
  const tarjeta = async (nombre) => within((await screen.findByRole('heading', { name: nombre })).closest('article'));

  it('en la lista muestra el teléfono real, o dice que no hay', async () => {
    apiMocks.listar.mockResolvedValue([recepcionista('Eva', { telefono: '+505 1234 5678' }), recepcionista('Iris', { telefono: null })]);
    render(<Perfil />);

    expect((await tarjeta('Eva Demo')).getByText('+505 1234 5678')).toBeInTheDocument();
    expect((await tarjeta('Iris Demo')).getByText('Sin teléfono')).toBeInTheDocument();
    expect(screen.queryByText(/0000 0000/)).not.toBeInTheDocument();
  });

  it('si el perfil no tiene teléfono lo dice', async () => {
    apiMocks.perfil.mockResolvedValue({ nombres: 'Ana', email: 'ana@ejemplo.com', telefono: null, activo: true });
    render(<Perfil />);

    await screen.findAllByText('ana@ejemplo.com');
    const telefono = screen.getByText('Teléfono').parentElement.parentElement;
    expect(within(telefono).getByText('Sin teléfono')).toBeInTheDocument();
  });

  it('cuenta como activos solo a los activos', async () => {
    apiMocks.listar.mockResolvedValue([
      recepcionista('Ana', { email: 'ana@spartangym.com' }), recepcionista('Eva', { activo: true }), recepcionista('Omar', { activo: false }),
    ]);
    render(<Perfil />);

    expect(await screen.findByText('2 activos')).toBeInTheDocument();
    expect((await tarjeta('Omar Demo')).getByText('Inactivo')).toBeInTheDocument();
  });

  it('no muestra el contador de gimnasios ni textos fijos', async () => {
    render(<Perfil />);

    await screen.findAllByText('Spartan Gym');
    expect(screen.queryByText('Gimnasios')).not.toBeInTheDocument();
    expect(screen.queryByText(/cuenta activa|sincronizado/i)).not.toBeInTheDocument();
  });

  it('si la API no responde no inventa un estado', async () => {
    apiMocks.perfil.mockRejectedValue(new Error('sin red'));
    apiMocks.listar.mockRejectedValue(new Error('sin red'));
    render(<Perfil />);

    await screen.findByText('No se pudo cargar el perfil desde la API.');
    expect(screen.queryByText('Activo')).not.toBeInTheDocument();
    expect(screen.queryByText(/0000 0000/)).not.toBeInTheDocument();
  });
});
