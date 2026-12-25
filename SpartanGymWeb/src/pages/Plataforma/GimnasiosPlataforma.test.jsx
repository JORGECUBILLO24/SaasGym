import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { BrowserRouter, Link, MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import GimnasiosPlataforma from './GimnasiosPlataforma';
import Volver from './Volver';

const mocks = vi.hoisted(() => ({ listar: vi.fn(), resumen: vi.fn() }));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const hace = (dias) => new Date(Date.now() - dias * 86_400_000).toISOString();
const gimnasio = (id, nombre, cambios = {}, suscripcion = {}) => ({
  id, nombre, slug: id, moneda: 'NIO', activo: true, fechaAlta: hace(200), sucursales: 2, sociosRegistrados: 90,
  sociosConAccesoHoy: 40, ultimaActividad: hace(1), ...cambios,
  suscripcion: { estado: 'AL_DIA', enPrueba: false, proximoCobro: '2027-04-15', diasRestantes: 31, total: 12.5, monedaCobro: 'USD', porDarDeBaja: false, ...suscripcion },
});
const LISTA = [
  gimnasio('norte', 'Iron Norte'),
  gimnasio('sur', 'Titan Sur', { activo: false, sociosConAccesoHoy: 0, ultimaActividad: null }, { estado: 'SIN_COBRO', proximoCobro: null, diasRestantes: null }),
  gimnasio('este', 'Atlas Este', { sociosConAccesoHoy: 75 }, { estado: 'POR_VENCER', proximoCobro: '2027-03-20', diasRestantes: 5 }),
];
const RESUMEN = {
  gimnasiosActivos: 2, sociosConAcceso: 1115, ingresoMensualEsperado: [{ moneda: 'NIO', total: 1500 }, { moneda: 'USD', total: 25 }],
  cobrosPorVencer: 1, cobrosVencidos: 0, suspendidosPorPago: 0, porDarDeBaja: 0,
};

const Direccion = () => <output data-testid="direccion">{useLocation().search}</output>;
const abrir = (ruta = '/plataforma') => render(
  <MemoryRouter initialEntries={[ruta]}>
    <Direccion />
    <Routes>
      <Route path="/plataforma" element={<GimnasiosPlataforma />} />
      <Route path="/plataforma/gimnasios/:id" element={<Volver />} />
    </Routes>
  </MemoryRouter>,
);
const tabla = () => screen.findByRole('table', { name: 'Gimnasios' });
const nombres = async () => within(await tabla()).getAllByRole('link').map((enlace) => enlace.textContent);
const fila = async (nombre) => within(await tabla()).getByRole('link', { name: nombre }).closest('tr');

describe('gimnasios de la plataforma', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mocks.listar.mockResolvedValue(LISTA);
    mocks.resumen.mockResolvedValue(RESUMEN);
  });

  it('la franja resume sin sumar monedas distintas', async () => {
    abrir();
    const franja = await screen.findByRole('region', { name: 'Resumen' });
    const dato = async (nombre) => (await within(franja).findByText(nombre)).parentElement;
    expect(await dato('Gimnasios activos')).toHaveTextContent('2');
    expect(await dato('Socios con acceso')).toHaveTextContent('1,115');
    expect(await dato('Ingreso mensual esperado')).toHaveTextContent('C$ 1,500.00');
    expect(await dato('Ingreso mensual esperado')).toHaveTextContent('US$ 25.00');
    expect(await dato('Cobros por vencer')).toHaveTextContent('1');
  });

  it('sin precios puestos, el ingreso esperado lo dice', async () => {
    mocks.resumen.mockResolvedValue({ ...RESUMEN, ingresoMensualEsperado: [] });
    abrir();
    expect((await screen.findByText('Ingreso mensual esperado')).parentElement).toHaveTextContent('Sin cobros activos');
  });

  it('cada fila lleva los siete datos y su enlace al detalle', async () => {
    abrir();
    const este = await fila('Atlas Este');
    expect(within(este).getByRole('link')).toHaveAttribute('href', '/plataforma/gimnasios/este');
    expect(within(este).getAllByRole('cell').map((celda) => celda.textContent))
      .toEqual(['Atlas Esteeste', 'Activo', 'Por vencer', '20 mar 2027en 5 días', '75', '2', 'ayer']);
    const sur = await fila('Titan Sur');
    ['Suspendido', 'Sin cobro', 'Sin actividad'].forEach((texto) => expect(sur).toHaveTextContent(texto));
  });

  it('enseña el número y el administrador, y también se busca por ellos', async () => {
    const administradores = [{ id: 'u1', nombre: 'Ana Pérez', correo: 'ana@ejemplo.test' }, { id: 'u2', nombre: 'Luis Mora', correo: 'luis@ejemplo.test' }];
    mocks.listar.mockResolvedValue([{ ...LISTA[0], numero: 1001, administradores }, { ...LISTA[2], numero: 1002, administradores: [] }]);
    abrir();
    expect(await fila('Iron Norte')).toHaveTextContent('N.º 1001, norteAna Pérez y 1 más');
    fireEvent.change(screen.getByLabelText('Buscar gimnasio'), { target: { value: 'luis' } });
    expect(await nombres()).toEqual(['Iron Norte']);
    fireEvent.change(screen.getByLabelText('Buscar gimnasio'), { target: { value: '1002' } });
    expect(await nombres()).toEqual(['Atlas Este']);
  });

  it('«Necesitan atención» sale solo si hay algo', async () => {
    const { unmount } = abrir();
    const seccion = await screen.findByRole('region', { name: 'Necesitan atención' });
    expect(within(seccion).getAllByRole('listitem')).toHaveLength(1);
    expect(seccion).toHaveTextContent('Atlas Este');
    expect(seccion).toHaveTextContent('El pago vence en 5 días');
    unmount();

    mocks.listar.mockResolvedValue([LISTA[0]]);
    abrir();
    await fila('Iron Norte');
    expect(screen.queryByRole('region', { name: 'Necesitan atención' })).not.toBeInTheDocument();
  });

  it('si son muchos, enseña los más urgentes y deja ver el resto', async () => {
    mocks.listar.mockResolvedValue(Array.from({ length: 9 }, (_, i) => gimnasio(`g${i}`, `Gimnasio ${i}`, {}, { estado: 'VENCIDO', diasRestantes: -1 })));
    abrir();
    const seccion = await screen.findByRole('region', { name: 'Necesitan atención' });
    expect(within(seccion).getAllByRole('listitem')).toHaveLength(5);
    fireEvent.click(within(seccion).getByRole('button', { name: 'Ver los 9' }));
    expect(within(seccion).getAllByRole('listitem')).toHaveLength(9);
  });

  it('busca, filtra y ordena, y la dirección lo recuerda al volver del detalle', async () => {
    abrir();
    expect(await nombres()).toEqual(['Atlas Este', 'Iron Norte', 'Titan Sur']);

    fireEvent.click(screen.getByRole('button', { name: 'Socios con acceso' }));
    expect(await nombres()).toEqual(['Atlas Este', 'Iron Norte', 'Titan Sur']);
    expect(screen.getByRole('columnheader', { name: 'Socios con acceso' })).toHaveAttribute('aria-sort', 'descending');
    fireEvent.click(screen.getByRole('button', { name: 'Socios con acceso' }));
    expect(await nombres()).toEqual(['Titan Sur', 'Iron Norte', 'Atlas Este']);

    fireEvent.change(screen.getByLabelText('Mostrar'), { target: { value: 'suspendidos' } });
    expect(await nombres()).toEqual(['Titan Sur']);
    fireEvent.change(screen.getByLabelText('Mostrar'), { target: { value: '' } });
    fireEvent.change(screen.getByLabelText('Buscar gimnasio'), { target: { value: 'iron' } });
    expect(await nombres()).toEqual(['Iron Norte']);
    expect(screen.getByText('1 de 3')).toBeInTheDocument();
    expect(screen.getByTestId('direccion')).toHaveTextContent('buscar=iron');
  });

  it('«Gimnasios» en el detalle vuelve a la misma búsqueda', async () => {
    abrir('/plataforma?buscar=i&mostrar=al-dia');
    fireEvent.click(within(await fila('Iron Norte')).getByRole('link'));
    fireEvent.click(screen.getByRole('link', { name: 'Gimnasios' }));
    expect(await nombres()).toEqual(['Iron Norte']);
    expect(screen.getByLabelText('Buscar gimnasio')).toHaveValue('i');
  });

  it('abre con lo que diga la dirección', async () => {
    abrir('/plataforma?mostrar=por-vencer');
    expect(await nombres()).toEqual(['Atlas Este']);
  });

  it('al escribir en medio de la búsqueda el cursor no salta', async () => {
    window.history.replaceState(null, '', '/plataforma?buscar=gimsio');
    render(<BrowserRouter><GimnasiosPlataforma /></BrowserRouter>);
    const campo = await screen.findByLabelText('Buscar gimnasio');
    await userEvent.type(campo, 'na', { initialSelectionStart: 3, initialSelectionEnd: 3 });
    expect(campo).toHaveValue('gimnasio');
    await waitFor(() => expect(window.location.search).toBe('?buscar=gimnasio'));
    window.history.replaceState(null, '', '/');
  });

  it('«Gimnasios» del menú quita la búsqueda', async () => {
    render(
      <MemoryRouter initialEntries={['/plataforma?buscar=iron']}>
        <Link to="/plataforma">Menú</Link><GimnasiosPlataforma />
      </MemoryRouter>,
    );
    expect(await nombres()).toEqual(['Iron Norte']);
    fireEvent.click(screen.getByRole('link', { name: 'Menú' }));
    expect(await nombres()).toHaveLength(3);
    expect(screen.getByLabelText('Buscar gimnasio')).toHaveValue('');
  });

  it('en celular también se invierte el orden', async () => {
    abrir();
    await tabla();
    fireEvent.click(screen.getByRole('button', { name: 'Invertir el orden' }));
    expect(await nombres()).toEqual(['Titan Sur', 'Iron Norte', 'Atlas Este']);
  });

  it('en celular el orden se elige en una lista', async () => {
    abrir();
    await tabla();
    fireEvent.change(screen.getByLabelText('Ordenar por'), { target: { value: 'socios' } });
    expect(await nombres()).toEqual(['Atlas Este', 'Iron Norte', 'Titan Sur']);
    expect(screen.getByTestId('direccion')).toHaveTextContent('orden=-socios');
  });

  it('si nada coincide, ofrece quitar los filtros', async () => {
    abrir('/plataforma?buscar=zzz');
    fireEvent.click(await screen.findByRole('button', { name: 'Quitar filtros' }));
    expect(await nombres()).toHaveLength(3);
  });

  it('sin gimnasios invita a registrar el primero', async () => {
    mocks.listar.mockResolvedValue([]);
    abrir();
    expect(await screen.findByRole('link', { name: 'Registra el primero' })).toHaveAttribute('href', '/plataforma/registrar');
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('si la lista falla se puede reintentar; si falla el resumen, la lista sigue', async () => {
    mocks.listar.mockRejectedValueOnce(new Error('Error 503'));
    mocks.resumen.mockRejectedValue(new Error('Error 503'));
    abrir();
    expect(await screen.findByText('No se pudo cargar la lista de gimnasios.')).toBeInTheDocument();
    expect(screen.queryByText(/Todavía no hay gimnasios/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Actualizar' }));
    expect(await fila('Iron Norte')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText('No se pudo cargar la lista de gimnasios.')).not.toBeInTheDocument());
    expect(screen.getByText('No se pudo cargar el resumen.')).toBeInTheDocument();
  });

  it('nunca muestra el dinero que gana un gimnasio: solo lo que paga', async () => {
    abrir();
    expect(await tabla()).not.toHaveTextContent(/C\$|US\$/);
  });
});
