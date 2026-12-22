import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Finanzas from './Finanzas';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(), crear: vi.fn(), cuentas: vi.fn(), socios: vi.fn(), tipos: vi.fn(), moneda: { codigo: 'USD' },
}));

vi.mock('../../../utils/configuracionApp', async (original) => ({
  ...(await original()),
  useConfiguracionApp: () => ({ currency: mocks.moneda.codigo }),
}));

vi.mock('../../../services/api', async (original) => ({
  ...(await original()),
  finanzasApi: { listar: mocks.listar, crear: mocks.crear },
  cuentasBancariasApi: { listar: mocks.cuentas },
  transferenciasApi: { listar: vi.fn(() => Promise.resolve([])) },
  sociosApi: { listar: mocks.socios },
  membresiasApi: { tipos: mocks.tipos },
  pagosApi: {},
}));

const movimiento = (id, tipo, monto, categoria, concepto = `Concepto ${id}`) => ({
  id, tipo, monto, categoria, concepto, metodo: 'Efectivo', fechaTransaccion: '2026-12-10T10:00:00',
});

beforeEach(() => {
  vi.clearAllMocks();
  mocks.moneda.codigo = 'USD';
  mocks.listar.mockResolvedValue([movimiento('1', 'ingreso', 200, 'Membresía'), movimiento('2', 'gasto', 50, 'Servicios')]);
  mocks.cuentas.mockResolvedValue([]);
  mocks.socios.mockResolvedValue([]);
  mocks.tipos.mockResolvedValue([]);
});

describe('pantalla de Finanzas', () => {
  it('tiene balance, movimientos y las cuentas para transferencias', async () => {
    render(<Finanzas />);

    expect(await screen.findByText('Concepto 1')).toBeInTheDocument();
    const resumen = within(screen.getByRole('region', { name: 'Resumen financiero' }));
    expect(resumen.getByText('US$ 150.00')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Movimientos' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Cuentas para transferencias' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Guardar movimiento' })).toBeInTheDocument();
  });

  it('ya no renueva planes: eso está en Membresías > Renovaciones', async () => {
    render(<Finanzas />);
    await screen.findByText('Concepto 1');

    expect(screen.queryByRole('button', { name: 'Renovar plan' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renovar y facturar' })).not.toBeInTheDocument();
    expect(screen.queryByText('Transferencias por confirmar')).not.toBeInTheDocument();
    expect(mocks.socios).not.toHaveBeenCalled();
    expect(mocks.tipos).not.toHaveBeenCalled();
  });
});
