import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CierreCaja from './CierreCaja';

const mocks = vi.hoisted(() => ({ abierta: vi.fn(), cierres: vi.fn(), cierre: vi.fn(), cerrar: vi.fn(), sucursales: vi.fn() }));

vi.mock('../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  formatearMoneda: (valor) => `C$ ${Number(valor).toFixed(2)}`,
}));
vi.mock('../services/api', () => ({ cajaApi: mocks, sucursalesApi: { listar: mocks.sucursales } }));

const metodos = [
  { metodo: 'Efectivo', ingresos: 920, gastos: 100, devuelto: 0, neto: 820 },
  { metodo: 'Tarjeta', ingresos: 900, gastos: 0, devuelto: 0, neto: 900 },
  { metodo: 'Transferencia', ingresos: 0, gastos: 0, devuelto: 0, neto: 0 },
];
const abierta = {
  sucursalId: 'suc-1', sucursal: 'Centro', desde: '2026-12-01T06:00:00-06:00', registros: 4, metodos, neto: 1720, efectivo: 820,
};
const cerrada = {
  id: 'c1', sucursalId: 'suc-1', sucursal: 'Centro', desde: abierta.desde, hasta: '2026-12-01T20:00:00-06:00', fondo: 500, neto: 1720,
  esperado: 1320, contado: 1300, diferencia: -20, nota: 'Vuelto mal dado', cerradoPor: 'recepcion@ejemplo.test', metodos: null,
};

const escribir = (etiqueta, valor) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value: valor } });
const cerrar = () => fireEvent.click(screen.getByRole('button', { name: 'Cerrar caja' }));

describe('cierre de caja', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.abierta.mockResolvedValue(abierta);
    mocks.cierres.mockResolvedValue([]);
    mocks.cerrar.mockResolvedValue({ ...cerrada, metodos });
    mocks.sucursales.mockResolvedValue([{ id: 'suc-1', nombre: 'Centro', principal: true }, { id: 'suc-2', nombre: 'Norte' }]);
  });

  it('enseña lo cobrado por método y calcula la diferencia al contar', async () => {
    render(<CierreCaja />);
    const tabla = await screen.findByRole('table', { name: 'Cobrado por método' });
    expect(within(tabla).getByText('C$ 820.00')).toBeInTheDocument();

    escribir('Fondo con que empezó la caja', '500');
    expect(screen.getByText('C$ 1320.00')).toBeInTheDocument();
    escribir('Efectivo contado', '1300');

    expect(screen.getByRole('status', { name: 'Diferencia' })).toHaveTextContent('Faltan C$ 20.00');
  });

  it('si no cuadra pide una nota y no envía nada', async () => {
    render(<CierreCaja />);
    await screen.findByRole('table', { name: 'Cobrado por método' });
    escribir('Efectivo contado', '800');
    cerrar();

    expect(await screen.findByText('Escribe qué pasó con la diferencia.')).toBeInTheDocument();
    expect(mocks.cerrar).not.toHaveBeenCalled();
  });

  it('sin escribir lo contado no se cierra: vacío no es cero', async () => {
    render(<CierreCaja />);
    await screen.findByRole('table', { name: 'Cobrado por método' });
    cerrar();

    expect(await screen.findByText('Escribe cuánto efectivo contaste.')).toBeInTheDocument();
    expect(mocks.cerrar).not.toHaveBeenCalled();
  });

  it('cierra con lo escrito y una clave, y vuelve a pedir la caja', async () => {
    render(<CierreCaja />);
    await screen.findByRole('table', { name: 'Cobrado por método' });
    escribir('Fondo con que empezó la caja', '500');
    escribir('Efectivo contado', '1300');
    escribir(/Nota/, 'Vuelto mal dado');
    cerrar();

    await waitFor(() => expect(mocks.cerrar).toHaveBeenCalledWith(
      { sucursalId: 'suc-1', fondo: 500, contado: 1300, nota: 'Vuelto mal dado' }, expect.any(String),
    ));
    expect(await screen.findByText(/Caja cerrada/)).toBeInTheDocument();
    expect(mocks.abierta).toHaveBeenCalledTimes(2);
  });

  it('administración elige la sucursal; recepción no', async () => {
    const { unmount } = render(<CierreCaja conSucursal />);
    fireEvent.change(await screen.findByLabelText('Sucursal'), { target: { value: 'suc-2' } });
    await waitFor(() => expect(mocks.abierta).toHaveBeenLastCalledWith('suc-2'));
    unmount();

    render(<CierreCaja />);
    await screen.findByRole('table', { name: 'Cobrado por método' });
    expect(screen.queryByLabelText('Sucursal')).not.toBeInTheDocument();
  });

  it('un cierre anterior se vuelve a consultar con su detalle', async () => {
    mocks.cierres.mockResolvedValue([cerrada]);
    mocks.cierre.mockResolvedValue({ ...cerrada, metodos });
    render(<CierreCaja />);

    fireEvent.click(await screen.findByRole('button', { name: /Ver el cierre/ }));

    const dialogo = await screen.findByRole('dialog');
    expect(await within(dialogo).findByRole('table')).toBeInTheDocument();
    expect(within(dialogo).getByText('Vuelto mal dado')).toBeInTheDocument();
    expect(within(dialogo).getByText('recepcion@ejemplo.test')).toBeInTheDocument();
  });

  it('sin cobros nuevos no ofrece cerrar', async () => {
    mocks.abierta.mockResolvedValue({ ...abierta, registros: 0 });
    render(<CierreCaja />);
    expect(await screen.findByText(/No hay cobros ni gastos/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cerrar caja' })).not.toBeInTheDocument();
  });
});
