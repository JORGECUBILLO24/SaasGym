import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Membresias from './Membresias';
import { membresiasApi } from '../../../services/api';

vi.mock('../../../services/api', () => ({
  membresiasApi: { tipos: vi.fn(), crearTipo: vi.fn(), actualizarTipo: vi.fn(), eliminarTipo: vi.fn(), actualizarImagen: vi.fn() },
}));

const PLANES = [
  { id: 1, nombre: 'Básico', precio: 500, duracionDias: 15, beneficios: 'Acceso a la sucursal', incluyeComidas: false, incluyeFotoFisico: false },
  { id: 2, nombre: 'Completo', precio: 900, duracionDias: 30, beneficios: '', incluyeComidas: true, incluyeFotoFisico: true },
];
const fila = async (nombre) => within((await screen.findByText(nombre)).closest('tr'));

beforeEach(() => {
  vi.clearAllMocks();
  membresiasApi.tipos.mockResolvedValue(PLANES);
  membresiasApi.crearTipo.mockResolvedValue({});
  membresiasApi.actualizarTipo.mockResolvedValue({});
});

describe('planes de membresía', () => {
  it('la lista dice qué abre cada plan y el formulario no estorba hasta pedirlo', async () => {
    render(<Membresias />);

    expect((await fila('Básico')).getByText('Solo lo básico')).toBeInTheDocument();
    expect((await fila('Completo')).getByText('Comidas y Foto del estado físico')).toBeInTheDocument();
    expect(screen.queryByLabelText('Nombre')).not.toBeInTheDocument();
  });

  it('un plan nuevo nace sin funciones y guarda las que se activen', async () => {
    render(<Membresias />);
    await fila('Básico');
    await userEvent.click(screen.getByRole('button', { name: 'Nuevo plan' }));
    expect(screen.getByRole('checkbox', { name: /Comidas/ })).not.toBeChecked();
    expect(screen.getByRole('checkbox', { name: /Foto del estado físico/ })).not.toBeChecked();

    await userEvent.type(screen.getByLabelText('Nombre'), 'Premium');
    await userEvent.type(screen.getByLabelText(/^Precio/), '1200,50');
    await userEvent.click(screen.getByRole('checkbox', { name: /Comidas/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Guardar plan' }));

    expect(membresiasApi.crearTipo).toHaveBeenCalledWith({
      nombre: 'Premium', precio: 1200.5, duracionDias: 30, beneficios: '', incluyeComidas: true, incluyeFotoFisico: false,
    });
    expect(await screen.findByText(/Plan «Premium» guardado/)).toBeInTheDocument();
  });

  it('al editar se le puede quitar una función a un plan', async () => {
    render(<Membresias />);
    await userEvent.click(await screen.findByRole('button', { name: 'Editar membresía Completo' }));
    await userEvent.click(screen.getByRole('checkbox', { name: /Foto del estado físico/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }));

    expect(membresiasApi.actualizarTipo).toHaveBeenCalledWith(2, expect.objectContaining({ incluyeComidas: true, incluyeFotoFisico: false }));
  });

  it('sin precio no envía y lo dice en su campo', async () => {
    render(<Membresias />);
    await fila('Básico');
    await userEvent.click(screen.getByRole('button', { name: 'Nuevo plan' }));
    await userEvent.type(screen.getByLabelText('Nombre'), 'Premium');
    await userEvent.click(screen.getByRole('button', { name: 'Guardar plan' }));

    expect(screen.getByText('Escribe un precio válido, por ejemplo 30.50.')).toBeInTheDocument();
    expect(membresiasApi.crearTipo).not.toHaveBeenCalled();
  });

  it('eliminar pide confirmación', async () => {
    membresiasApi.eliminarTipo.mockResolvedValue({});
    render(<Membresias />);
    await userEvent.click(await screen.findByRole('button', { name: 'Eliminar membresía Básico' }));
    expect(membresiasApi.eliminarTipo).not.toHaveBeenCalled();

    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Eliminar' }));
    expect(membresiasApi.eliminarTipo).toHaveBeenCalledWith(1);
  });
});
