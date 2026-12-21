import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Inicio from './Inicio';

const enDias = (dias) => {
  const fecha = new Date();
  fecha.setDate(fecha.getDate() + dias);
  return `${fecha.getFullYear()}-${String(fecha.getMonth() + 1).padStart(2, '0')}-${String(fecha.getDate()).padStart(2, '0')}`;
};

vi.mock('../../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  obtenerNombreGimnasio: () => 'Iron Norte',
  formatearMoneda: (valor) => `C$ ${valor}`,
}));
let resumenReporte;
let inicioRecepcion;

vi.mock('../../../services/api', () => ({
  reportesApi: { resumen: () => resumenReporte() },
  personalApi: { listar: () => Promise.resolve([{ activo: true }, { activo: false }]) },
  inventarioApi: {
    listar: () => Promise.resolve([
      { id: 'p1', nombre: 'Agua', stock: 2, unidad: 'unidad', sucursalId: 's1' },
      { id: 'p2', nombre: 'Proteína en polvo', stock: 2270, unidad: 'g', sucursalId: 's1' },
      { id: 'p3', nombre: 'Creatina', stock: 300, unidad: 'g', sucursalId: 's1' },
    ]),
  },
  operacionApi: {
    inicioRecepcion: () => inicioRecepcion(),
  },
  membresiasApi: { tipos: () => Promise.resolve([{}, {}]) },
  sucursalesApi: { listar: () => Promise.resolve([{ id: 's1', nombre: 'Sucursal Centro' }]) },
}));

describe('inicio del administrador', () => {
  beforeEach(() => {
    resumenReporte = () => Promise.resolve({ totalSocios: 40, membresiasActivas: 25, ingresosTotales: 1000, margenNeto: 30 });
    inicioRecepcion = () => Promise.resolve({
      membresiasActivas: 25,
      proximosVencimientos: [{ id: 'm1', socio: 'Ana López', tipoMembresia: 'Mensual', fechaVencimiento: enDias(3) }],
    });
  });

  it('muestra lo que requiere atención en vez de repetir el menú', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const vencimientos = await screen.findByRole('region', { name: 'Membresías por vencer' });
    expect(await within(vencimientos).findByText('Ana López')).toBeInTheDocument();
    expect(within(vencimientos).getByText('En 3 días')).toBeInTheDocument();

    const stock = screen.getByRole('region', { name: 'Productos por reponer' });
    expect(within(stock).getByText('Agua')).toBeInTheDocument();
    expect(within(stock).getByText('Creatina')).toBeInTheDocument();
    // 2270 g no es stock bajo aunque sea más de 5: el umbral va según la unidad.
    expect(within(stock).queryByText('Proteína en polvo')).not.toBeInTheDocument();
    expect(within(stock).getAllByText('Sucursal Centro')).toHaveLength(2);

    expect(screen.queryByText('Rendimiento')).not.toBeInTheDocument();
    expect(screen.queryByText('Turnos')).not.toBeInTheDocument();
    expect(screen.queryByText('Gestion de usuarios')).not.toBeInTheDocument();
  });

  // vi.mock se eleva sobre las declaraciones: las funciones se leen en cada llamada, así cada prueba cambia la respuesta.
  const tarjetaSocios = async () => {
    const titulo = await screen.findByText('Socios activos');
    return titulo.closest('article');
  };

  it('cuenta como activos solo los socios con membresía vigente', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    expect(await within(tarjeta).findByText('25')).toBeInTheDocument();
    expect(within(tarjeta).getByText('De 40 registrados')).toBeInTheDocument();
  });

  it('un cero real del reporte no se reemplaza por otro dato', async () => {
    resumenReporte = () => Promise.resolve({ totalSocios: 12, membresiasActivas: 0 });
    inicioRecepcion = () => Promise.resolve({ membresiasActivas: 7, proximosVencimientos: [] });
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    expect(await within(tarjeta).findByText('De 12 registrados')).toBeInTheDocument();
    expect(within(tarjeta).getByText('0')).toBeInTheDocument();
  });

  it('si el reporte falla usa el conteo de recepción', async () => {
    resumenReporte = () => Promise.reject(new Error('sin conexión'));
    inicioRecepcion = () => Promise.resolve({ membresiasActivas: 9, proximosVencimientos: [] });
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    expect(await within(tarjeta).findByText('9')).toBeInTheDocument();
    expect(within(tarjeta).getByText('Con membresía vigente')).toBeInTheDocument();
  });
  it('si el reporte y recepción fallan, la tarjeta dice "No se pudo cargar" y no un 0', async () => {
    resumenReporte = () => Promise.reject(new Error('sin conexión'));
    inicioRecepcion = () => Promise.reject(new Error('sin conexión'));
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    expect(await within(tarjeta).findByText('No se pudo cargar')).toBeInTheDocument();
    expect(within(tarjeta).queryByText('0')).not.toBeInTheDocument();
    expect(within(tarjeta).getByRole('button', { name: 'Reintentar' })).toBeInTheDocument();

    // Ingresos también depende del reporte; "Por vencer" y su lista, de recepción.
    const ingresos = screen.getByText('Ingresos mes').closest('article');
    expect(within(ingresos).getByText('No se pudo cargar')).toBeInTheDocument();
    expect(within(ingresos).queryByText('C$ 0')).not.toBeInTheDocument();
    const vencimientos = screen.getByRole('region', { name: 'Membresías por vencer' });
    expect(within(vencimientos).getByText('No se pudo cargar')).toBeInTheDocument();
    expect(within(vencimientos).queryByText('Ninguna membresía vence en los próximos 15 días.')).not.toBeInTheDocument();
  });

  it('Reintentar vuelve a pedir los datos y los muestra', async () => {
    let falla = true;
    resumenReporte = () => (falla ? Promise.reject(new Error('sin conexión')) : Promise.resolve({ totalSocios: 40, membresiasActivas: 25, ingresosTotales: 1000, margenNeto: 30 }));
    inicioRecepcion = () => (falla ? Promise.reject(new Error('sin conexión')) : Promise.resolve({ membresiasActivas: 25, proximosVencimientos: [] }));
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    const boton = await within(tarjeta).findByRole('button', { name: 'Reintentar' });
    falla = false;
    await userEvent.click(boton);

    expect(await within(tarjeta).findByText('25')).toBeInTheDocument();
    expect(within(tarjeta).queryByText('No se pudo cargar')).not.toBeInTheDocument();
  });

  it('con todo en orden no aparece ningún "No se pudo cargar"', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    expect(await within(tarjeta).findByText('25')).toBeInTheDocument();
    expect(screen.queryByText('No se pudo cargar')).not.toBeInTheDocument();
  });
});
