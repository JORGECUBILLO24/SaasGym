import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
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
let inicioMes;

vi.mock('../../../services/api', () => ({
  reportesApi: { resumen: () => resumenReporte(), inicio: () => inicioMes() },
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
  sucursalesApi: { listar: () => Promise.resolve([{ id: 's1', nombre: 'Sucursal Centro' }]) },
}));

describe('inicio del administrador', () => {
  beforeEach(() => {
    resumenReporte = () => Promise.resolve({ totalSocios: 40, membresiasActivas: 25, ingresosTotales: 1000, margenNeto: 30 });
    inicioRecepcion = () => Promise.resolve({
      membresiasActivas: 25,
      proximosVencimientos: [{ id: 'm1', socio: 'Ana López', tipoMembresia: 'Mensual', fechaVencimiento: enDias(3) }],
    });
    inicioMes = () => Promise.resolve({
      ingresosMes: 640,
      gastosMes: 160,
      margenMes: 75,
      ingresosTramoAnterior: 533.33,
      inicioTramoAnterior: '2026-11-01',
      finTramoAnterior: '2026-11-21',
      variacionIngresos: 20,
      sociosConVencimiento: 4,
      sociosRenovados: 2,
      tasaRenovacion: 50,
      transferenciasPorValidar: 3,
      pedidosPorRetirar: 0,
    });
  });

  it('no dice que está en tiempo real ni muestra una versión fija', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    expect(await screen.findByRole('heading', { name: 'Operación de Iron Norte' })).toBeInTheDocument();
    expect(screen.queryByText(/tiempo real|Versión/i)).not.toBeInTheDocument();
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

    // "Por vencer" y su lista dependen de recepción.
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

  it('Ingresos mes muestra solo el mes en curso y su margen, no el total histórico', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const ingresos = (await screen.findByText('Ingresos mes')).closest('article');
    expect(await within(ingresos).findByText('C$ 640')).toBeInTheDocument();
    expect(within(ingresos).getByText('75% margen del mes')).toBeInTheDocument();
    expect(within(ingresos).queryByText('C$ 1000')).not.toBeInTheDocument();
  });

  it('Rendimiento compara contra el mismo tramo del mes anterior y muestra la renovación', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const rendimiento = await screen.findByRole('region', { name: 'Rendimiento' });
    expect(await within(rendimiento).findByText('Ingresos suben 20 %')).toBeInTheDocument();
    expect(within(rendimiento).getByText('+20%')).toBeInTheDocument();
    expect(within(rendimiento).getByText(/Ingresos vs 1–21 nov/)).toBeInTheDocument();
    expect(within(rendimiento).getByText('Renovación 30 días: 50% (2 de 4)')).toBeInTheDocument();
  });

  it('lo que hay que atender va antes que las cifras', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const orden = [
      await screen.findByRole('region', { name: 'Pendientes' }),
      screen.getByRole('region', { name: 'Membresías por vencer' }),
      screen.getByRole('region', { name: 'Productos por reponer' }),
      screen.getByText('Ingresos mes'),
    ];
    orden.slice(1).forEach((bloque, i) => {
      expect(orden[i].compareDocumentPosition(bloque) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });
  });

  it('con una sucursal elegida dice qué bloques siguen siendo de todas', async () => {
    render(
      <MemoryRouter>
        <Routes>
          <Route element={<Outlet context={{ unaSucursal: true }} />}>
            <Route path="/" element={<Inicio />} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Próximos 15 días · Todas las sucursales')).toBeInTheDocument();
    expect(await screen.findByText('Cuentas activas · Todas las sucursales')).toBeInTheDocument();
  });

  it('sin ingresos en el mes el margen dice "—" y no "0%"', async () => {
    inicioMes = () => Promise.resolve({ ingresosMes: 0, margenMes: 0, variacionIngresos: null, tasaRenovacion: null });
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const ingresos = (await screen.findByText('Ingresos mes')).closest('article');
    expect(await within(ingresos).findByText('— margen del mes')).toBeInTheDocument();
    expect(within(ingresos).queryByText(/0% margen/)).not.toBeInTheDocument();
  });

  it('Rendimiento marca la baja con flecha hacia abajo', async () => {
    inicioMes = () => Promise.resolve({ ingresosMes: 90, variacionIngresos: -8.5, inicioTramoAnterior: '2026-11-01', finTramoAnterior: '2026-11-21', tasaRenovacion: null });
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const rendimiento = await screen.findByRole('region', { name: 'Rendimiento' });
    expect(await within(rendimiento).findByText('Ingresos bajan 8.5 %')).toBeInTheDocument();
    expect(within(rendimiento).getByText('−8.5%')).toBeInTheDocument();
    expect(within(rendimiento).getByText('Renovación 30 días: nadie venció')).toBeInTheDocument();
  });

  it('sin ingresos el mes anterior dice "Sin datos del mes anterior" en vez de un porcentaje', async () => {
    inicioMes = () => Promise.resolve({ ingresosMes: 90, ingresosTramoAnterior: 0, variacionIngresos: null, tasaRenovacion: 100, sociosRenovados: 1, sociosConVencimiento: 1 });
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const rendimiento = await screen.findByRole('region', { name: 'Rendimiento' });
    expect(await within(rendimiento).findByText('Sin datos del mes anterior')).toBeInTheDocument();
    expect(within(rendimiento).queryByText(/%$/)).not.toBeInTheDocument();
  });

  it('Pendientes muestra cuántos hay, "Todo al día" en cero, y lleva a su pantalla', async () => {
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route path="/admin" element={<Inicio />} />
          <Route path="/admin/membresias/transferencias" element={<p>Transferencias por validar</p>} />
          <Route path="/admin/tienda/pedidos" element={<p>Pedidos de la app</p>} />
        </Routes>
      </MemoryRouter>,
    );

    const pendientes = await screen.findByRole('region', { name: 'Pendientes' });
    const transferencias = await within(pendientes).findByRole('button', { name: /Transferencias por validar/ });
    expect(transferencias).toHaveTextContent('3');
    const pedidos = within(pendientes).getByRole('button', { name: /Pedidos de la app por retirar/ });
    expect(pedidos).toHaveTextContent('Todo al día');

    await userEvent.click(transferencias);
    expect(await screen.findByText('Transferencias por validar')).toBeInTheDocument();
  });

  it('el botón de pedidos lleva a ventas', async () => {
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route path="/admin" element={<Inicio />} />
          <Route path="/admin/tienda/pedidos" element={<p>Pedidos de la app</p>} />
        </Routes>
      </MemoryRouter>,
    );

    const pendientes = await screen.findByRole('region', { name: 'Pendientes' });
    await userEvent.click(await within(pendientes).findByRole('button', { name: /Pedidos de la app por retirar/ }));
    expect(await screen.findByText('Pedidos de la app')).toBeInTheDocument();
  });

  it('si falla el inicio del mes, Ingresos, Rendimiento y Pendientes dicen "No se pudo cargar" y no un 0', async () => {
    inicioMes = () => Promise.reject(new Error('sin conexión'));
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const ingresos = (await screen.findByText('Ingresos mes')).closest('article');
    expect(await within(ingresos).findByText('No se pudo cargar')).toBeInTheDocument();
    expect(within(ingresos).queryByText('C$ 0')).not.toBeInTheDocument();
    expect(within(ingresos).getByRole('button', { name: 'Reintentar' })).toBeInTheDocument();

    const rendimiento = screen.getByRole('region', { name: 'Rendimiento' });
    expect(within(rendimiento).getByText('No se pudo cargar')).toBeInTheDocument();
    expect(within(rendimiento).queryByText('Sin datos del mes anterior')).not.toBeInTheDocument();

    const pendientes = screen.getByRole('region', { name: 'Pendientes' });
    expect(within(pendientes).getByText('No se pudo cargar')).toBeInTheDocument();
    expect(within(pendientes).queryByText('Todo al día')).not.toBeInTheDocument();

    // Lo que no depende de esa petición se sigue viendo.
    const socios = await tarjetaSocios();
    expect(within(socios).getByText('25')).toBeInTheDocument();
  });

  it('con todo en orden no aparece ningún "No se pudo cargar"', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const tarjeta = await tarjetaSocios();
    expect(await within(tarjeta).findByText('25')).toBeInTheDocument();
    expect(screen.queryByText('No se pudo cargar')).not.toBeInTheDocument();
  });
});
