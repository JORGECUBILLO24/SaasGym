import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Clases from './Clases';

const mocks = vi.hoisted(() => ({
  semana: vi.fn(), crear: vi.fn(), cambiar: vi.fn(), quitar: vi.fn(), reservas: vi.fn(), reservar: vi.fn(), soltar: vi.fn(), asistencia: vi.fn(),
  sucursales: vi.fn(), socios: vi.fn(),
}));
vi.mock('../services/api', () => ({ clasesApi: mocks, sucursalesApi: { listar: mocks.sucursales }, sociosApi: { listar: mocks.socios } }));
vi.mock('../utils/fechaLocal', async (original) => ({ ...(await original()), hoyLocal: () => '2026-12-25' }));

const YOGA = { claseId: 'c1', fecha: '2026-12-25', nombre: 'Yoga', descripcion: '', instructor: 'Luis', sucursalId: 'suc-1', sucursal: 'Centro', diaSemana: 5, hora: '18:00', minutos: 60, cupo: 10, ocupados: 10, empezo: false, miReserva: null };

describe('clases', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.semana.mockResolvedValue([YOGA, { ...YOGA, claseId: 'c2', nombre: 'Boxeo', fecha: '2026-12-26', ocupados: 1 }]);
    mocks.reservas.mockResolvedValue([{ id: 'r1', socioId: 's1', socio: 'Ana Paz', telefono: null, asistio: null }]);
    mocks.sucursales.mockResolvedValue([{ id: 'suc-1', nombre: 'Centro' }]);
    mocks.socios.mockResolvedValue([{ id: 's2', nombres: 'Beto', apellidos: 'Ruiz', email: 'b@ejemplo.test' }]);
  });

  it('enseña la semana por día y cuántos lugares quedan', async () => {
    render(<Clases />);
    const hoy = await screen.findByRole('region', { name: /^Hoy/ });
    expect(within(hoy).getByText('Yoga')).toBeInTheDocument();
    expect(within(hoy).getByText('Llena')).toBeInTheDocument();
    expect(within(screen.getByRole('region', { name: /^Mañana/ })).getByText('Quedan 9 lugares')).toBeInTheDocument();
    // Recepción no crea clases.
    expect(screen.queryByRole('button', { name: 'Nueva clase' })).not.toBeInTheDocument();
  });

  it('sin clases, invita a crear la primera', async () => {
    mocks.semana.mockResolvedValue([]);
    render(<Clases administra />);
    expect(await screen.findByText('Todavía no hay clases')).toBeInTheDocument();
  });

  it('recepción apunta a un socio y marca quién vino', async () => {
    mocks.reservar.mockResolvedValue({});
    mocks.asistencia.mockResolvedValue({});
    render(<Clases />);
    fireEvent.click(await screen.findByRole('button', { name: 'Ver la lista de Boxeo, 26 dic 2026, 18:00' }));
    expect(await screen.findByText('Ana Paz')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Ana Paz vino' }));
    await waitFor(() => expect(mocks.asistencia).toHaveBeenCalledWith('r1', true));

    fireEvent.change(screen.getByRole('combobox'), { target: { value: 'beto' } });
    fireEvent.click(await screen.findByText('Beto Ruiz'));
    fireEvent.click(await screen.findByRole('button', { name: 'Apuntar' }));
    await waitFor(() => expect(mocks.reservar).toHaveBeenCalledWith('c2', { fecha: '2026-12-26', socioId: 's2' }, expect.any(String)));
  });

  it('administración crea una clase y revisa los campos', async () => {
    mocks.crear.mockResolvedValue({ id: 'c3' });
    render(<Clases administra />);
    fireEvent.click(await screen.findByRole('button', { name: 'Nueva clase' }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar clase' }));
    expect(await screen.findByText('Escribe el nombre de la clase.')).toBeInTheDocument();
    expect(mocks.crear).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Spinning' } });
    fireEvent.change(screen.getByLabelText('Día'), { target: { value: '3' } });
    fireEvent.change(screen.getByLabelText('Hora'), { target: { value: '06:30' } });
    fireEvent.change(screen.getByLabelText('Cupo'), { target: { value: '15' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar clase' }));
    await waitFor(() => expect(mocks.crear).toHaveBeenCalledWith({
      nombre: 'Spinning', descripcion: null, instructor: null, sucursalId: 'suc-1', diaSemana: 3, hora: '06:30', minutos: 60, cupo: 15,
    }, expect.any(String)));
  });

  it('quitar una clase pide confirmación', async () => {
    mocks.quitar.mockResolvedValue({});
    render(<Clases administra />);
    fireEvent.click(await screen.findByRole('button', { name: 'Editar Yoga' }));
    fireEvent.click(screen.getByRole('button', { name: 'Quitar clase' }));
    expect(mocks.quitar).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Quitar clase' }));
    await waitFor(() => expect(mocks.quitar).toHaveBeenCalledWith('c1'));
  });
});
