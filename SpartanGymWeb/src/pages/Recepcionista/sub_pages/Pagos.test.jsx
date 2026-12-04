import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Pagos from './Pagos';

const mocks = vi.hoisted(() => ({
  renovar: vi.fn(),
  pagos: vi.fn(),
  listarSocios: vi.fn(),
  tipos: vi.fn(),
}));

vi.mock('../../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  formatearMoneda: (valor) => `C$ ${valor}`,
}));

vi.mock('../../../components/TransferenciasPendientes', () => ({ default: () => null }));

vi.mock('../../../services/api', () => ({
  membresiasApi: { tipos: mocks.tipos },
  operacionApi: { pagos: mocks.pagos },
  pagosApi: { renovar: mocks.renovar },
  sociosApi: { listar: mocks.listarSocios },
}));

describe('pagos de recepción', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.pagos.mockResolvedValue([]);
    mocks.listarSocios.mockResolvedValue([
      {
        id: 'socio-1',
        nombres: 'Ana',
        apellidos: 'López',
        tipoMembresiaSiguienteId: 2,
        tipoMembresiaSiguiente: 'Plan Plus',
      },
    ]);
    mocks.tipos.mockResolvedValue([
      { id: 1, nombre: 'Plan Base', precio: 10 },
      { id: 2, nombre: 'Plan Plus', precio: 20 },
    ]);
    mocks.renovar.mockResolvedValue({});
  });

  it('preselecciona el plan solicitado y lo registra al cobrar', async () => {
    render(<Pagos />);

    const selects = await screen.findAllByRole('combobox');
    fireEvent.change(selects[0], { target: { value: 'socio-1' } });

    expect(selects[1]).toHaveValue('2');
    expect(screen.getByRole('status')).toHaveTextContent('El socio pidió cambiar a Plan Plus');

    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));
    await waitFor(() => {
      expect(mocks.renovar).toHaveBeenCalledWith({
        idSocio: 'socio-1',
        idTipoMembresia: 2,
        metodoPago: 'Efectivo',
      });
    });
  });
});
