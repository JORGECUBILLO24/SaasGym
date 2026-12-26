import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Conexiones from './Conexiones';

const mocks = vi.hoisted(() => ({ listar: vi.fn(), crear: vi.fn(), quitar: vi.fn(), sucursales: vi.fn() }));
vi.mock('../../../services/api', () => ({ clavesApi: mocks, sucursalesApi: { listar: mocks.sucursales } }));

const puerta = { id: 'k1', tipo: 'PUERTA', nombre: 'Torniquete', sucursal: 'Centro', todasLasSucursales: false, terminaEn: 'a1b2', usadaEn: null };

describe('puertas y sistemas', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.listar.mockResolvedValue([puerta]);
    mocks.sucursales.mockResolvedValue([{ id: 's1', nombre: 'Centro' }, { id: 's2', nombre: 'Norte' }]);
    mocks.crear.mockResolvedValue({ ...puerta, clave: 'clave-de-prueba' });
    mocks.quitar.mockResolvedValue(null);
  });
  const listo = async (nombre) => {
    await screen.findByText('Torniquete');
    fireEvent.click(screen.getByRole('button', { name: nombre }));
  };

  it('dice si la puerta ya se conectó', async () => {
    render(<Conexiones />);
    expect(await screen.findByText('Todavía no se conecta')).toBeInTheDocument();
    expect(screen.getByText('Puerta de Centro')).toBeInTheDocument();
  });

  it('explica que el socio escanea con su app el QR de la entrada', async () => {
    render(<Conexiones />);
    expect(await screen.findByText(/^Abre cuando el socio escanea con su app el QR/)).toBeInTheDocument();
  });

  it('crea la clave de una puerta para su sucursal y la enseña una sola vez', async () => {
    render(<Conexiones />);
    await listo('Agregar puerta');
    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Entrada norte' } });
    fireEvent.change(screen.getByLabelText('Sucursal'), { target: { value: 's2' } });
    fireEvent.submit(screen.getByLabelText('Nombre').closest('form'));
    expect(await screen.findByText('clave-de-prueba')).toBeInTheDocument();
    expect(mocks.crear).toHaveBeenCalledWith({ tipo: 'PUERTA', nombre: 'Entrada norte', sucursalId: 's2', todasLasSucursales: false });

    fireEvent.click(screen.getByRole('button', { name: 'Ya la guardé' }));
    expect(screen.queryByText('clave-de-prueba')).not.toBeInTheDocument();
  });

  it('la clave de un sistema no lleva sucursal', async () => {
    render(<Conexiones />);
    await listo('Crear clave');
    expect(screen.queryByLabelText('Sucursal')).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Contabilidad' } });
    fireEvent.submit(screen.getByLabelText('Nombre').closest('form'));
    await waitFor(() => expect(mocks.crear).toHaveBeenCalledWith({ tipo: 'SISTEMA', nombre: 'Contabilidad', sucursalId: null, todasLasSucursales: false }));
  });

  it('pregunta antes de quitar una clave', async () => {
    render(<Conexiones />);
    await listo('Quitar la clave Torniquete');
    expect(screen.getByText('Esa puerta deja de abrir en ese momento.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sí, quitar' }));
    await waitFor(() => expect(mocks.quitar).toHaveBeenCalledWith('k1'));
  });
});
