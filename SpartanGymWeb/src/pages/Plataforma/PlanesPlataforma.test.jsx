import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PlanesPlataforma from './PlanesPlataforma';

const mocks = vi.hoisted(() => Object.fromEntries(['planes', 'crearPlan', 'editarPlan', 'eliminarPlan', 'listar'].map((nombre) => [nombre, vi.fn()])));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const TODO = ['TIENDA', 'FINANZAS', 'REPORTES', 'RUTINAS', 'PAGINA', 'COMIDAS_IA'];
const PLANES = [
  { id: 'a', nombre: 'Uno', descripcion: 'Una sede', precio: 20, moneda: 'USD', maxSucursales: 1, maxPersonal: 5, maxSocios: 200, modulos: ['TIENDA', 'RUTINAS'], activo: true, publico: true, gimnasios: 2 },
  { id: 'b', nombre: 'Libre', descripcion: null, precio: 900, moneda: 'NIO', maxSucursales: null, maxPersonal: null, maxSocios: null, modulos: TODO, activo: false, publico: false, gimnasios: 0 },
];

const abrir = async (lista = PLANES) => {
  mocks.planes.mockResolvedValue(lista);
  render(<PlanesPlataforma />, { wrapper: MemoryRouter });
  await screen.findByRole('button', { name: 'Crear plan' });
};
const dialogo = () => within(screen.getByRole('dialog'));
const escribir = (etiqueta, valor) => fireEvent.change(dialogo().getByLabelText(etiqueta), { target: { value: valor } });
const fila = (nombre) => screen.getByText(nombre, { selector: 'strong' }).closest('tr');

const cliente = (id, numero, nombre, cambios = {}) => ({
  id, numero, nombre, slug: nombre.toLowerCase().replace(' ', '-'), activo: true, plan: null, planId: null, administradores: [],
  suscripcion: { estado: 'AL_DIA', total: 20, monedaCobro: 'USD' }, ...cambios,
});
const CLIENTES = [
  cliente('7b1f0c52-0000-4000-8000-000000000002', 1002, 'Titan Sur', { administradores: [{ id: 'u2', nombre: 'Luis Mora', correo: 'luis@ejemplo.test' }] }),
  cliente('7b1f0c51-0000-4000-8000-000000000001', 1001, 'Iron Norte', { plan: 'Uno', planId: 'a', administradores: [{ id: 'u1', nombre: 'Ana Pérez', correo: 'ana@ejemplo.test' }] }),
];

describe('planes de la plataforma', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mocks.listar.mockResolvedValue(CLIENTES);
  });

  const clientes = async () => within(await screen.findByRole('table', { name: 'Clientes' })).getAllByRole('link').map((enlace) => enlace.textContent);
  const buscar = (texto) => fireEvent.change(screen.getByLabelText('Buscar cliente'), { target: { value: texto } });

  it('dice quién tiene cada plan, y se busca por número, id, administrador o gimnasio', async () => {
    await abrir();
    expect(await clientes()).toEqual(['Iron Norte', 'Titan Sur']);
    expect(screen.getByRole('link', { name: 'Iron Norte' }).closest('tr')).toHaveTextContent('1001Iron Norteiron-norteAna Pérezana@ejemplo.testUnoUS$ 20.00Al día');
    for (const [texto, esperado] of [['n.º 1002', 'Titan Sur'], ['7b1f0c51', 'Iron Norte'], ['ana perez', 'Iron Norte'], ['luis@ej', 'Titan Sur'], ['mora sur', 'Titan Sur']]) {
      buscar(texto);
      expect(await clientes(), texto).toEqual([esperado]);
    }
    buscar('nadie');
    fireEvent.click(screen.getByRole('button', { name: 'Quitar filtros' }));
    expect(await clientes()).toHaveLength(2);
    fireEvent.change(screen.getByLabelText('Plan'), { target: { value: 'ninguno' } });
    expect(await clientes()).toEqual(['Titan Sur']);
  });

  it('desde un plan se llega a quienes lo tienen', async () => {
    await abrir();
    await clientes();
    fireEvent.click(screen.getByRole('button', { name: 'Ver quién tiene Uno: 2' }));
    expect(await clientes()).toEqual(['Iron Norte']);
    expect(screen.getByRole('heading', { name: 'Clientes y sus planes' })).toHaveFocus();
  });

  it('si los clientes no cargan, los planes se siguen viendo', async () => {
    mocks.listar.mockRejectedValue(new Error('sin conexión'));
    await abrir();
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudieron cargar los clientes.');
    expect(screen.getByRole('table', { name: 'Planes' })).toBeInTheDocument();
  });

  it('enseña precio, límites, partes y cuántos lo tienen', async () => {
    await abrir();
    ['US$ 20.00', '200', 'Tienda, Rutinas', '2'].forEach((texto) => expect(within(fila('Uno')).getByText(texto)).toBeInTheDocument());
    expect(within(fila('Libre')).getAllByText('Sin límite')).toHaveLength(3);
    expect(fila('Libre')).toHaveTextContent('Ya no se ofrece');
    expect(fila('Uno')).toHaveTextContent('En la página principal');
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
      modulos: TODO.filter((modulo) => modulo !== 'FINANZAS'), activo: true, publico: false, aplicarPrecio: false,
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
