import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Puestos from './Puestos';

const mocks = vi.hoisted(() => ({ listar: vi.fn(), crear: vi.fn(), cambiar: vi.fn(), quitar: vi.fn() }));
vi.mock('../../../services/api', () => ({ puestosApi: mocks }));

const permisos = [
  { id: 'COBRAR', nombre: 'Cobrar membresías', roles: ['ROLE_ADMIN', 'ROLE_RECEPCIONISTA'] },
  { id: 'PLANES', nombre: 'Cambiar planes y precios', roles: ['ROLE_ADMIN'] },
];
const cajera = { id: 'p1', nombre: 'Cajera', rol: 'ROLE_RECEPCIONISTA', permisos: ['COBRAR'], personas: 2 };

describe('puestos', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.listar.mockResolvedValue({ puestos: [cajera], permisos });
    mocks.crear.mockResolvedValue(cajera);
    mocks.quitar.mockResolvedValue(null);
  });

  it('dice qué puede cada puesto y cuántos lo tienen', async () => {
    render(<Puestos />);
    expect(await screen.findByText('Cajera')).toBeInTheDocument();
    expect(screen.getByText('Cobrar membresías')).toBeInTheDocument();
    expect(screen.getByText('2 personas')).toBeInTheDocument();
  });

  it('solo ofrece los permisos del rol, y no manda los que dejaron de aplicar', async () => {
    render(<Puestos />);
    fireEvent.click(await screen.findByRole('button', { name: 'Crear puesto' }));
    fireEvent.change(screen.getByLabelText('Rol'), { target: { value: 'ROLE_ADMIN' } });
    fireEvent.click(screen.getByLabelText('Cambiar planes y precios'));
    fireEvent.click(screen.getByLabelText('Cobrar membresías'));
    fireEvent.change(screen.getByLabelText('Rol'), { target: { value: 'ROLE_RECEPCIONISTA' } });
    expect(screen.queryByLabelText('Cambiar planes y precios')).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: ' Caja de tarde ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar puesto' }));
    await waitFor(() => expect(mocks.crear).toHaveBeenCalledWith({ nombre: 'Caja de tarde', rol: 'ROLE_RECEPCIONISTA', permisos: ['COBRAR'] }));
    expect(await screen.findByText('Puesto «Caja de tarde» guardado.')).toBeInTheDocument();
  });

  it('sin nombre no guarda, y si la API lo rechaza lo dice sin perder lo escrito', async () => {
    mocks.crear.mockRejectedValue(new Error('Ya hay un puesto con ese nombre.'));
    render(<Puestos />);
    fireEvent.click(await screen.findByRole('button', { name: 'Crear puesto' }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar puesto' }));
    expect(await screen.findByText('Escribe el nombre del puesto.')).toBeInTheDocument();
    expect(mocks.crear).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Cajera' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar puesto' }));
    expect(await screen.findByText('Ya hay un puesto con ese nombre.')).toBeInTheDocument();
    expect(screen.getByLabelText('Nombre')).toHaveValue('Cajera');
  });

  it('pregunta antes de quitar', async () => {
    render(<Puestos />);
    fireEvent.click(await screen.findByRole('button', { name: 'Quitar el puesto Cajera' }));
    expect(mocks.quitar).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Sí, quitar' }));
    await waitFor(() => expect(mocks.quitar).toHaveBeenCalledWith('p1'));
  });
});
