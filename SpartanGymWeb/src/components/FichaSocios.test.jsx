import { fireEvent, render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import FichaSocios from './FichaSocios';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(),
  ficha: vi.fn(),
}));

vi.mock('../services/api', () => ({
  sociosApi: { listar: mocks.listar, ficha: mocks.ficha },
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
