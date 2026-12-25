import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CheckIn from './CheckIn';
import { asistenciasApi, sociosApi } from '../../../services/api';

vi.mock('../../../services/api', () => ({
  asistenciasApi: { qrValidacion: vi.fn(() => Promise.reject(new Error('sin QR en la prueba'))), checkIn: vi.fn() },
  operacionApi: { asistenciasRecientes: vi.fn(() => Promise.resolve([])) },
  sociosApi: { listar: vi.fn() },
  urlArchivoApi: () => '',
}));

const SOCIOS = [
  { id: 's1', nombres: 'Marta Elena', apellidos: 'Núñez', email: 'marta@ejemplo.test', tipoMembresia: 'Mensual' },
  { id: 's2', nombres: 'Marta', apellidos: 'Solís', email: 'solis@ejemplo.test' },
];

const buscar = async (texto) => {
  render(<CheckIn />);
  await waitFor(() => expect(sociosApi.listar).toHaveBeenCalled());
  const campo = screen.getByRole('searchbox', { name: 'Buscar socio por nombre' });
  fireEvent.change(campo, { target: { value: texto } });
  return campo;
};
const ficha = () => within(screen.getByRole('region', { name: 'Información del socio' }));

beforeEach(() => {
  vi.clearAllMocks();
  sociosApi.listar.mockResolvedValue(SOCIOS);
});

describe('check-in: búsqueda por nombre', () => {
  it('encuentra sin tildes y registra a quien se toca', async () => {
    asistenciasApi.checkIn.mockResolvedValue({ estado: 'Permitido', mensaje: 'Asistencia validada.' });
    await buscar('nunez');

    fireEvent.click(await screen.findByRole('button', { name: 'Registrar entrada de Marta Elena Núñez' }));

    expect(await ficha().findByText('Puede entrar')).toBeInTheDocument();
    expect(ficha().getByRole('heading', { name: 'Marta Elena Núñez' })).toBeInTheDocument();
    expect(asistenciasApi.checkIn).toHaveBeenCalledExactlyOnceWith('s1');
  });

  it('con dos personas posibles, Enter no registra a ninguna', async () => {
    const campo = await buscar('marta');
    expect(await screen.findByText('2 socios')).toBeInTheDocument();

    fireEvent.submit(campo.closest('form'));
    expect(asistenciasApi.checkIn).not.toHaveBeenCalled();
  });
});

describe('check-in: quien ya entró hoy', () => {
  it('puede volver a entrar, y se dice que ya había entrado', async () => {
    const mensaje = 'Ya había entrado hoy a las 2:00 PM. Puede volver a pasar.';
    asistenciasApi.checkIn.mockResolvedValue({ estado: 'Permitido', mensaje, reingreso: true });
    await buscar('nunez');
    fireEvent.click(await screen.findByRole('button', { name: 'Registrar entrada de Marta Elena Núñez' }));
    expect(await ficha().findByText('Puede volver a entrar')).toBeInTheDocument();
    expect(ficha().getByText(mensaje)).toBeInTheDocument();
  });
});

describe('check-in: el resultado dice qué pasó y por qué', () => {
  it.each([
    ['Sin membresia', 'Sin membresía activa', 'El socio debe renovarla en recepción.'],
    ['Suspendido', 'Acceso suspendido', 'Acceso suspendido por administración. No permitas el ingreso.'],
    ['Denegado', 'Acceso denegado', 'La cuenta del socio está desactivada.'],
  ])('%s', async (estado, titulo, mensaje) => {
    asistenciasApi.checkIn.mockResolvedValue({ estado, mensaje });
    const campo = await buscar('solis');
    await screen.findByRole('button', { name: 'Registrar entrada de Marta Solís' });
    fireEvent.submit(campo.closest('form'));

    expect(await ficha().findByText(titulo)).toBeInTheDocument();
    expect(ficha().getByText(mensaje)).toBeInTheDocument();
    expect(screen.queryByText('Puede entrar')).not.toBeInTheDocument();
  });

  it('si la entrada queda pero la lista no se actualiza, no parece que falló', async () => {
    asistenciasApi.checkIn.mockResolvedValue({ estado: 'Permitido', mensaje: 'Asistencia validada.' });
    await buscar('solis');
    const boton = await screen.findByRole('button', { name: 'Registrar entrada de Marta Solís' });
    sociosApi.listar.mockRejectedValue(new Error('sin red'));
    fireEvent.click(boton);

    await waitFor(() => expect(sociosApi.listar).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.queryByRole('button', { name: /^Registrar entrada de/ })).not.toBeInTheDocument());
    expect(ficha().getByText('Puede entrar')).toBeInTheDocument();
    expect(screen.queryByText('No se registró la entrada')).not.toBeInTheDocument();
  });

  it('si la API falla dice que no se registró, con el motivo', async () => {
    asistenciasApi.checkIn.mockRejectedValue(new Error('Sin conexión con el servidor.'));
    await buscar('solis');
    fireEvent.click(await screen.findByRole('button', { name: 'Registrar entrada de Marta Solís' }));

    expect(await ficha().findByText('No se registró la entrada')).toBeInTheDocument();
    expect(ficha().getByText('Sin conexión con el servidor.')).toBeInTheDocument();
  });
});
