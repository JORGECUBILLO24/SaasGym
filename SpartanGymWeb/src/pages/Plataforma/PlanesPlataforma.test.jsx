import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PlanesPlataforma from './PlanesPlataforma';

const mocks = vi.hoisted(() => Object.fromEntries(['planes', 'crearPlan', 'editarPlan', 'eliminarPlan'].map((nombre) => [nombre, vi.fn()])));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const TODO = ['TIENDA', 'FINANZAS', 'REPORTES', 'RUTINAS', 'PAGINA', 'COMIDAS_IA'];
const PLANES = [
  { id: 'a', nombre: 'Uno', descripcion: 'Una sede', precio: 20, moneda: 'USD', maxSucursales: 1, maxPersonal: 5, maxSocios: 200, modulos: ['TIENDA', 'RUTINAS'], activo: true, gimnasios: 2 },
  { id: 'b', nombre: 'Libre', descripcion: null, precio: 900, moneda: 'NIO', maxSucursales: null, maxPersonal: null, maxSocios: null, modulos: TODO, activo: false, gimnasios: 0 },
];

const abrir = async (lista = PLANES) => {
  mocks.planes.mockResolvedValue(lista);
  render(<PlanesPlataforma />, { wrapper: MemoryRouter });
  await screen.findByRole('button', { name: 'Crear plan' });
};
const dialogo = () => within(screen.getByRole('dialog'));
const escribir = (etiqueta, valor) => fireEvent.change(dialogo().getByLabelText(etiqueta), { target: { value: valor } });
const fila = (nombre) => screen.getByText(nombre, { selector: 'strong' }).closest('tr');

describe('planes de la plataforma', () => {
  beforeEach(() => vi.resetAllMocks());

  it('enseña precio, límites, partes y cuántos lo tienen', async () => {
    await abrir();
    ['US$ 20.00', '200', 'Tienda, Rutinas', '2'].forEach((texto) => expect(within(fila('Uno')).getByText(texto)).toBeInTheDocument());
    expect(within(fila('Libre')).getAllByText('Sin límite')).toHaveLength(3);
    expect(fila('Libre')).toHaveTextContent('Ya no se ofrece');
    // El que alguien tiene no se puede eliminar.
    expect(screen.queryByRole('button', { name: 'Eliminar Uno' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Eliminar Libre' })).toBeInTheDocument();
  });

  it('crea un plan: lo que se deja vacío va sin límite', async () => {
    await abrir([]);
    expect(screen.getByText(/Todavía no hay planes/)).toBeInTheDocument();
    mocks.crearPlan.mockResolvedValue({});
    fireEvent.click(screen.getByRole('button', { name: 'Crear plan' }));
    escribir('Nombre', ' Inicial ');
    escribir('Precio al mes', '15.5');
    escribir('Sucursales', '1');
    fireEvent.click(dialogo().getByRole('checkbox', { name: /^Finanzas/ }));
    fireEvent.click(dialogo().getByRole('button', { name: 'Crear plan' }));
    await waitFor(() => expect(mocks.crearPlan).toHaveBeenCalledExactlyOnceWith({
      nombre: 'Inicial', descripcion: null, precio: 15.5, moneda: 'USD', maxSucursales: 1, maxPersonal: null, maxSocios: null,
      modulos: TODO.filter((modulo) => modulo !== 'FINANZAS'), activo: true, aplicarPrecio: false,
    }));
    expect(await screen.findByText('Plan creado: Inicial.')).toHaveFocus();
  });

  it('al subir el precio pregunta si alcanza a los que ya lo tienen', async () => {
    await abrir();
    mocks.editarPlan.mockResolvedValue({});
    fireEvent.click(screen.getByRole('button', { name: 'Editar Uno' }));
    expect(dialogo().queryByRole('checkbox', { name: /Cambiarlo también/ })).not.toBeInTheDocument();
    escribir('Precio al mes', '25');
    fireEvent.click(dialogo().getByRole('checkbox', { name: /Cambiarlo también/ }));
    fireEvent.click(dialogo().getByRole('button', { name: 'Guardar plan' }));
    await waitFor(() => expect(mocks.editarPlan).toHaveBeenCalledWith('a', expect.objectContaining({ precio: 25, aplicarPrecio: true })));
  });

  it('el error de la API se ve en el formulario', async () => {
    await abrir();
    mocks.eliminarPlan.mockRejectedValue(Object.assign(new Error('Hay gimnasios con este plan.'), { status: 409 }));
    fireEvent.click(screen.getByRole('button', { name: 'Eliminar Libre' }));
    fireEvent.click(dialogo().getByRole('button', { name: 'Sí, eliminar' }));
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Hay gimnasios con este plan.');
  });

  it('si no cargan, deja reintentar', async () => {
    mocks.planes.mockRejectedValueOnce(new Error('sin conexión')).mockResolvedValue(PLANES);
    render(<PlanesPlataforma />, { wrapper: MemoryRouter });
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudieron cargar los planes.');
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
    expect(await screen.findByRole('table', { name: 'Planes' })).toBeInTheDocument();
  });
});
