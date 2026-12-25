import { fireEvent, render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import FichaSocios from './FichaSocios';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(),
  ficha: vi.fn(),
  congelar: vi.fn(),
  reanudar: vi.fn(),
}));

vi.mock('../utils/fechaLocal', async (original) => ({ ...(await original()), hoyLocal: () => '2026-12-25' }));
vi.mock('../services/api', () => ({
  sociosApi: mocks,
}));

const SOCIOS = [
  { id: 's1', nombres: 'Ana', apellidos: 'López', email: 'ana@ejemplo.com', cedula: '001-010190-0001A' },
  { id: 's2', nombres: 'Bruno', apellidos: 'Díaz', email: 'bruno@ejemplo.com', cedula: '001-020290-0002B' },
];

const buscar = (texto) => fireEvent.change(screen.getByLabelText('Buscar socio por nombre o cédula'), { target: { value: texto } });

describe('HU-07: ficha del socio', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.listar.mockResolvedValue(SOCIOS);
    mocks.ficha.mockResolvedValue({
      socio: { ...SOCIOS[0], telefono: '8888-0000', direccion: 'Managua', sucursal: 'Central', estadoAcceso: 'Activo' },
      membresia: { tipo: 'Mensual', fechaInicio: '2026-11-20', fechaVencimiento: '2026-12-20', diasRestantes: 17 },
      ultimasAsistencias: [{ id: 'a1', fechaHora: '2026-12-03T07:30:00' }],
    });
  });

  it('busca por cédula y abre la ficha con membresía y asistencias', async () => {
    render(<FichaSocios />);
    await vi.waitFor(() => expect(mocks.listar).toHaveBeenCalled());

    buscar('0002B');
    const resultados = await screen.findByRole('list', { name: 'Resultados de la búsqueda' });
    expect(within(resultados).getByText('Bruno Díaz')).toBeInTheDocument();
    expect(within(resultados).queryByText('Ana López')).not.toBeInTheDocument();

    buscar('ana');
    fireEvent.click(await screen.findByRole('button', { name: /Ana López/ }));

    const ficha = await screen.findByRole('region', { name: 'Ficha de Ana López' });
    expect(mocks.ficha).toHaveBeenCalledWith('s1');
    expect(within(ficha).getByText('001-010190-0001A')).toBeInTheDocument();
    expect(within(ficha).getByText('Mensual')).toBeInTheDocument();
    expect(within(ficha).getByText('17 días')).toBeInTheDocument();
    expect(within(ficha).getAllByRole('listitem')).toHaveLength(1);
  });

  it('congela la membresía hasta el día elegido y la reanuda', async () => {
    const congelada = {
      socio: { ...SOCIOS[0], estadoAcceso: 'Congelado', congeladoHasta: '2027-01-10' },
      membresia: { tipo: 'Mensual', fechaInicio: '2026-11-20', fechaVencimiento: '2027-02-20', diasRestantes: 17 }, ultimasAsistencias: [],
    };
    mocks.congelar.mockResolvedValue(congelada);
    mocks.reanudar.mockResolvedValue({ ...congelada, socio: SOCIOS[0] });
    render(<FichaSocios />);
    buscar('ana');
    fireEvent.click(await screen.findByRole('button', { name: /Ana López/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'Congelar' }));
    const dialogo = screen.getByRole('dialog');
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Congelar membresía' }));
    expect(mocks.congelar).not.toHaveBeenCalled();
    fireEvent.change(within(dialogo).getByLabelText('Último día que no viene'), { target: { value: '2027-01-10' } });
    fireEvent.change(within(dialogo).getByLabelText(/Motivo/), { target: { value: 'Viaje' } });
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Congelar membresía' }));
    expect(await screen.findByText(/Congelada hasta el 10 ene 2027/)).toBeInTheDocument();
    expect(mocks.congelar).toHaveBeenCalledWith('s1', { hasta: '2027-01-10', motivo: 'Viaje' });

    fireEvent.click(screen.getByRole('button', { name: 'Reanudar' }));
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Reanudar hoy' }));
    await vi.waitFor(() => expect(mocks.reanudar).toHaveBeenCalledWith('s1'));
    expect(await screen.findByRole('button', { name: 'Congelar' })).toBeInTheDocument();
  });

  it('muestra la racha, las recompensas alcanzadas y marca las entradas rechazadas', async () => {
    mocks.ficha.mockResolvedValue({
      socio: SOCIOS[0],
      membresia: null,
      ultimasAsistencias: [
        { id: 'a1', fechaHora: '2026-12-03T07:30:00', estado: 'Permitido' },
        { id: 'a2', fechaHora: '2026-12-02T07:30:00', estado: 'Sin membresia' },
        { id: 'a3', fechaHora: '2026-12-01T07:30:00' },
      ],
      racha: {
        racha: 16, fueHoy: false, mejorRacha: 20, nivel: 'EPICA', faltasMes: 2, faltasPermitidasMes: 3,
        alcanzadas: [{ id: 'r1', dias: 15, titulo: '10 % en tu mensualidad', tipo: 'DESCUENTO', porcentaje: 10, activa: true }],
        siguiente: { recompensa: { id: 'r2', dias: 30, titulo: 'Mes gratis', tipo: 'PREMIO', activa: true }, alcanzada: false, diasFaltantes: 14 },
      },
    });
    render(<FichaSocios />);
    await vi.waitFor(() => expect(mocks.listar).toHaveBeenCalled());

    buscar('ana');
    fireEvent.click(await screen.findByRole('button', { name: /Ana López/ }));
    const racha = await screen.findByRole('article', { name: 'Racha de asistencia' });
    expect(within(racha).getByText(/16 días/)).toBeInTheDocument();
    expect(within(racha).getByText('Épica')).toBeInTheDocument();
    expect(within(racha).getByText(/10 % en tu mensualidad/)).toBeInTheDocument();
    // Hereda el color de la recompensa, que sí cambia en modo claro.
    expect(within(racha).getByText('(15 días)').className).not.toMatch(/text-amber/);
    expect(within(racha).getByText(/Mes gratis, le faltan 14 días/)).toBeInTheDocument();
    expect(within(racha).getByText('No puede faltar más este mes: una falta y pierde la racha.')).toBeInTheDocument();

    const ficha = screen.getByRole('region', { name: 'Ficha de Ana López' });
    expect(within(ficha).getAllByText(/Rechazada/)).toHaveLength(1);
    expect(within(ficha).getByText('Rechazada: Sin membresía')).toBeInTheDocument();
  });

  it('mientras gana la racha dice cuántos días le faltan', async () => {
    mocks.ficha.mockResolvedValue({
      socio: SOCIOS[0], membresia: null, ultimasAsistencias: [],
      racha: { racha: 0, fueHoy: true, mejorRacha: 0, nivel: 'APAGADA', alcanzadas: [], siguiente: null, faltasMes: 0, faltasPermitidasMes: 3, diasParaEncender: 3 },
    });
    render(<FichaSocios />);
    await vi.waitFor(() => expect(mocks.listar).toHaveBeenCalled());

    buscar('ana');
    fireEvent.click(await screen.findByRole('button', { name: /Ana López/ }));
    const racha = await screen.findByRole('article', { name: 'Racha de asistencia' });
    expect(within(racha).getByText('Le faltan 3 días de asistencia para ganar la racha.')).toBeInTheDocument();
  });

  it('sin resultados muestra un mensaje (CA3)', async () => {
    render(<FichaSocios />);
    await vi.waitFor(() => expect(mocks.listar).toHaveBeenCalled());

    buscar('Zacarías');
    expect(await screen.findByRole('status')).toHaveTextContent('No se encontró ningún socio con «Zacarías»');
  });

  it('si la API niega la ficha (otra sucursal) lo informa', async () => {
    mocks.ficha.mockRejectedValue(new Error('No tienes permiso para ver este socio.'));
    render(<FichaSocios />);
    await vi.waitFor(() => expect(mocks.listar).toHaveBeenCalled());

    buscar('ana');
    fireEvent.click(await screen.findByRole('button', { name: /Ana López/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No tienes permiso para ver este socio.');
  });

  it('una fecha de asistencia mal formada no rompe la ficha', async () => {
    mocks.ficha.mockResolvedValue({
      socio: SOCIOS[0], membresia: null, ultimasAsistencias: [{ id: 'a1', fechaHora: 'no-es-fecha' }],
    });
    render(<FichaSocios />);
    await vi.waitFor(() => expect(mocks.listar).toHaveBeenCalled());

    buscar('ana');
    fireEvent.click(await screen.findByRole('button', { name: /Ana López/ }));
    const ficha = await screen.findByRole('region', { name: 'Ficha de Ana López' });
    expect(within(ficha).getByText('no-es-fecha')).toBeInTheDocument();
    expect(within(ficha).getByText('Sin membresía activa.')).toBeInTheDocument();
  });
});
