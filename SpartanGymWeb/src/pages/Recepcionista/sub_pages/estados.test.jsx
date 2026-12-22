import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Asistencias from './Asistencias';
import CheckIn from './CheckIn';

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
