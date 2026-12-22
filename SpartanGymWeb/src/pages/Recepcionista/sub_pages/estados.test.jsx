import { fireEvent, render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Asistencias from './Asistencias';
import CheckIn from './CheckIn';
import { operacionApi } from '../../../services/api';

const RECIENTES = [
  { id: 'a1', socio: 'Socia Permitida', estado: 'Permitido', fechaHora: '2026-12-01T10:00:00' },
  { id: 'a2', socio: 'Socio Vencido', estado: 'Sin membresia', fechaHora: '2026-12-01T10:05:00' },
];

vi.mock('../../../services/api', () => ({
  asistenciasApi: { qrValidacion: vi.fn(() => Promise.reject(new Error('sin QR en la prueba'))) },
  operacionApi: { asistenciasRecientes: vi.fn(() => Promise.resolve(RECIENTES)) },
  sociosApi: { listar: vi.fn(() => Promise.resolve([])) },
  urlArchivoApi: () => '',
}));

const fila = async (nombre) => (await screen.findByText(nombre)).closest('tr');

describe('estado de cada entrada: el que mandó la API', () => {
  beforeEach(() => vi.clearAllMocks());

  it('el historial del check-in no marca como permitida una entrada sin membresía', async () => {
    render(<CheckIn />);
    expect(within(await fila('Socia Permitida')).getByText('Permitido')).toHaveClass('text-ok');
    const vencido = within(await fila('Socio Vencido'));
    expect(vencido.queryByText('Permitido')).not.toBeInTheDocument();
    expect(vencido.getByText('Sin membresía')).toHaveClass('text-aviso');
  });

  it('el control de asistencias muestra en verde una entrada permitida', async () => {
    render(<Asistencias />);
    expect(within(await fila('Socia Permitida')).getByText('Permitido')).toHaveClass('text-ok');
    expect(within(await fila('Socio Vencido')).getByText('Sin membresía')).toHaveClass('text-aviso');
  });
});

describe('filtro del control de asistencias', () => {
  // Los cuatro valores que guarda la API, más null: los registros viejos, que ella trata como permitidos.
  const TODOS = [
    ['Socio Permitido', 'Permitido'], ['Socio Antiguo', null], ['Socio Sin Plan', 'Sin membresia'],
    ['Socio Suspendido', 'Suspendido'], ['Socio Denegado', 'Denegado'], ['Socio Raro', 'Otro motivo'],
  ].map(([socio, estado], i) => ({ id: `t${i}`, socio, estado, fechaHora: '2026-12-01T10:00:00' }));
  const visibles = () => TODOS.map((a) => a.socio).filter((socio) => screen.queryByText(socio));

  beforeEach(() => operacionApi.asistenciasRecientes.mockResolvedValue(TODOS));

  it('reparte todos los registros entre Permitido y Denegado', async () => {
    render(<Asistencias />);
    await screen.findByText('Socio Raro');

    fireEvent.click(screen.getByRole('button', { name: 'Todos' }));
    expect(screen.getByRole('button', { name: 'Permitido' })).toBeInTheDocument();
    const permitidos = visibles();
    expect(permitidos).toEqual(['Socio Permitido', 'Socio Antiguo']);

    fireEvent.click(screen.getByRole('button', { name: 'Permitido' }));
    expect(screen.getByRole('button', { name: 'Denegado' })).toBeInTheDocument();
    const denegados = visibles();
    expect(denegados).toEqual(['Socio Sin Plan', 'Socio Suspendido', 'Socio Denegado', 'Socio Raro']);
    expect([...permitidos, ...denegados].sort()).toEqual(TODOS.map((a) => a.socio).sort());

    fireEvent.click(screen.getByRole('button', { name: 'Denegado' }));
    expect(visibles()).toHaveLength(TODOS.length);
  });

  it('cada fila conserva el motivo real y un registro viejo se lee como permitido', async () => {
    render(<Asistencias />);
    expect(within(await fila('Socio Antiguo')).getByText('Permitido')).toHaveClass('text-ok');
    expect(within(await fila('Socio Sin Plan')).getByText('Sin membresía')).toBeInTheDocument();
    expect(within(await fila('Socio Suspendido')).getByText('Suspendido')).toBeInTheDocument();
    expect(within(await fila('Socio Denegado')).getByText('Denegado')).toHaveClass('text-error');
    expect(screen.queryByText('Presente')).not.toBeInTheDocument();
  });

  it('no tiene la columna del plan, que la API no envía', async () => {
    render(<Asistencias />);
    await screen.findByText('Socio Raro');
    expect(screen.getAllByRole('columnheader').map((th) => th.textContent)).toEqual(['Socio', 'Hora de entrada', 'Estado']);
    expect(screen.queryByText('Registrada')).not.toBeInTheDocument();
  });
});

describe('check-in: solo datos que sirven en recepción', () => {
  it('muestra cuándo expira el QR, no el código interno ni un texto fijo', async () => {
    render(<CheckIn />);
    expect(await screen.findByText('Expira')).toBeInTheDocument();
    expect(screen.queryByText('Flujo')).not.toBeInTheDocument();
    expect(screen.queryByText('Sesión')).not.toBeInTheDocument();
  });
});
