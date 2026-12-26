import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Finanzas from './Finanzas';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(), crear: vi.fn(), avisos: vi.fn(), anular: vi.fn(), cuentas: vi.fn(), socios: vi.fn(), tipos: vi.fn(), moneda: { codigo: 'USD' },
}));

vi.mock('../../../utils/configuracionApp', async (original) => ({
  ...(await original()),
  useConfiguracionApp: () => ({ currency: mocks.moneda.codigo }),
}));

vi.mock('../../../services/api', async (original) => ({
  ...(await original()),
  finanzasApi: { listar: mocks.listar, crear: mocks.crear, avisos: mocks.avisos, anular: mocks.anular },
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
  mocks.avisos.mockResolvedValue({ sinSucursal: 0, membresiasAMano: [] });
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

describe('lo que puede estar mal contado', () => {
  it('avisa de las membresías anotadas a mano y deja anular la que sobra', async () => {
    mocks.avisos.mockResolvedValue({ sinSucursal: 2, membresiasAMano: [movimiento('9', 'ingreso', 200, 'Membresía', 'Mensualidad Ana')] });
    mocks.anular.mockResolvedValue({});
    render(<Finanzas />);

    const revisar = within(await screen.findByRole('region', { name: 'Para revisar' }));
    expect(revisar.getByText(/2 movimientos sin sucursal/)).toBeInTheDocument();
    fireEvent.click(revisar.getByRole('button', { name: /Mensualidad Ana/, hidden: true }));
    fireEvent.change(screen.getByLabelText(/Motivo/), { target: { value: 'Ya cobrada' } });
    fireEvent.click(screen.getByRole('button', { name: 'Anular movimiento' }));

    await waitFor(() => expect(mocks.anular).toHaveBeenCalledWith('9', 'Ya cobrada', expect.any(String)));
  });

  it('solo se anula aquí lo anotado a mano', async () => {
    mocks.listar.mockResolvedValue([
      { ...movimiento('1', 'ingreso', 200, 'Membresía'), origen: 'PAGO' },
      { ...movimiento('2', 'ingreso', 20, 'Venta de productos'), origen: 'VENTA' },
      { ...movimiento('3', 'gasto', 50, 'Servicios'), origen: 'MANUAL' },
    ]);
    render(<Finanzas />);
    await screen.findByText('Concepto 3');
    expect(screen.getAllByRole('button', { name: /^Anular/ }).map((b) => b.getAttribute('aria-label'))).toEqual(['Anular Concepto 3']);
    expect(screen.queryByRole('region', { name: 'Para revisar' })).not.toBeInTheDocument();
  });
});

describe('movimientos', () => {
  const montos = () => [...document.querySelectorAll('.finance-transaction-amount')].map((nodo) => nodo.textContent);
  const guardarGasto = () => {
    fireEvent.click(screen.getByRole('button', { name: 'Gasto' }));
    fireEvent.change(screen.getByLabelText('Concepto'), { target: { value: 'Luz' } });
    fireEvent.change(screen.getByLabelText(/^Monto/), { target: { value: '12.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar movimiento' }));
  };

  it('egresos, cantidad de ingresos y signos salen de los movimientos', async () => {
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    const tarjeta = (titulo) => within(screen.getByRole('region', { name: 'Resumen financiero' })).getByText(titulo).parentElement;
    expect(tarjeta('Egresos')).toHaveTextContent('US$ 50.00');
    expect(tarjeta('Ingresos')).toHaveTextContent('US$ 200.00');
    expect(tarjeta('Ingresos')).toHaveTextContent('1 registro');
    expect(montos()).toEqual(['+ US$ 200.00', '− US$ 50.00']);
  });

  it('el filtro deja solo lo elegido', async () => {
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    fireEvent.click(screen.getByRole('button', { name: 'Gastos' }));
    expect(montos()).toEqual(['− US$ 50.00']);
    fireEvent.click(screen.getByRole('button', { name: 'Ingresos' }));
    expect(montos()).toEqual(['+ US$ 200.00']);
  });

  it('un gasto se guarda como gasto', async () => {
    mocks.crear.mockResolvedValue({});
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    guardarGasto();
    await waitFor(() => expect(mocks.crear).toHaveBeenCalledWith({
      tipo: 'gasto', concepto: 'Luz', monto: 12.5, metodo: 'Efectivo', categoria: 'Suplemento',
    }, expect.any(String)));
  });

  it('si ese movimiento ya estaba guardado, avisa que no se anotó otro', async () => {
    mocks.crear.mockResolvedValue({ repetido: true });
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    guardarGasto();

    expect(await screen.findByText(/Ese movimiento ya estaba guardado: no se anotó otro\./)).toBeInTheDocument();
  });

  it('lleva el aviso de error a la vista', async () => {
    const acercar = vi.fn();
    Element.prototype.scrollIntoView = acercar;
    mocks.crear.mockRejectedValue(new Error('No hubo respuesta del servidor.'));
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    guardarGasto();
    await screen.findByText('No hubo respuesta del servidor.');

    await waitFor(() => expect(acercar).toHaveBeenCalledWith({ block: 'nearest' }));
    delete Element.prototype.scrollIntoView;
  });

  it('no deja anotar membresías a mano: ya entran desde Renovaciones', async () => {
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    const opciones = [...screen.getByLabelText('Categoría').options].map((opcion) => opcion.value);
    expect(opciones).toEqual(['Suplemento', 'Servicios', 'Mantenimiento']);
    expect(leerCategorias()['Membresía']).toHaveTextContent('US$ 200.00');
  });

  it('si se guarda pero la lista no se actualiza, no parece que falló', async () => {
    mocks.crear.mockResolvedValue({});
    render(<Finanzas />);
    await screen.findByText('Concepto 1');
    mocks.listar.mockRejectedValue(new TypeError('Failed to fetch'));
    guardarGasto();
    expect(await screen.findByRole('alert')).toHaveTextContent('El movimiento se guardó, pero la lista no se pudo actualizar.');
    expect(screen.getByLabelText('Concepto')).toHaveValue('');
  });
});

// Lo que se lee en pantalla, pasado a centavos.
const centavos = (nodo) => Math.round(Number(nodo.textContent.replace(/[^0-9.-]/g, '')) * 100);

const leerCategorias = () => {
  const seccion = screen.getByRole('region', { name: 'Balance por categoría' });
  return Object.fromEntries([...seccion.querySelectorAll('dt')].map((dt) => [dt.textContent, dt.parentElement]));
};

const balanceNeto = () => centavos(
  within(screen.getByRole('region', { name: 'Resumen financiero' })).getByText('Balance neto').parentElement.querySelector('strong'),
);

const sumaDeCategorias = () => Object.values(leerCategorias())
  .reduce((total, item) => total + centavos(item.querySelector('dd')), 0);

describe('balance por categoría', () => {
  const revueltos = [
    movimiento('a', 'ingreso', 0.1, 'Membresía'),
    movimiento('b', 'ingreso', 0.2, 'Membresía '),
    movimiento('c', 'gasto', 0.3, 'membresía'),
    movimiento('d', 'ingreso', 172.5, 'Venta de productos'),
    movimiento('e', 'ingreso', 19.99, 'venta de productos'),
    movimiento('f', 'gasto', 900.45, 'Alquiler'),
    movimiento('g', 'ingreso', 33.33, ''),
    movimiento('h', 'gasto', 0.01, '   '),
    movimiento('i', 'ingreso', 66.67, null),
    movimiento('j', 'Ingreso', 10.05, undefined),
    movimiento('k', 'gasto', 45.1, 'Mantenimiento'),
  ];

  it('incluye todas las categorías de los movimientos, también Venta de productos', async () => {
    mocks.listar.mockResolvedValue(revueltos);
    render(<Finanzas />);
    await screen.findByText('Concepto a');

    const categorias = leerCategorias();
    expect(Object.keys(categorias)).toEqual([
      'Membresía', 'Suplemento', 'Servicios', 'Mantenimiento', 'Alquiler', 'Venta de productos', 'Sin categoría',
    ]);
    expect(categorias['Venta de productos']).toHaveTextContent('192.49');
    expect(categorias['Venta de productos']).toHaveTextContent('2 movimientos');
    expect(categorias['Sin categoría']).toHaveTextContent('110.04');
    expect(categorias['Sin categoría']).toHaveTextContent('4 movimientos');
    expect(categorias['Membresía']).toHaveTextContent('3 movimientos');
  });

  it('la suma de las categorías es siempre igual al balance neto', async () => {
    mocks.listar.mockResolvedValue(revueltos);
    render(<Finanzas />);
    await screen.findByText('Concepto a');

    expect(sumaDeCategorias()).toBe(balanceNeto());
    expect(balanceNeto()).toBe(-64302);
  });

  it('lo que queda en cero no se pinta como ganancia ni como pérdida', async () => {
    mocks.listar.mockResolvedValue(revueltos);
    render(<Finanzas />);
    await screen.findByText('Concepto a');

    const dd = leerCategorias()['Membresía'].querySelector('dd');
    expect(dd).toHaveTextContent('US$ 0.00');
    expect(dd).toHaveClass('text-gray-200');
  });
});

it('un balance negativo se lee «- US$ 165.00» en el resumen y en su categoría', async () => {
  mocks.listar.mockResolvedValue([movimiento('1', 'gasto', 165, 'Servicios')]);
  render(<Finanzas />);
  await screen.findByText('Concepto 1');

  const resumen = screen.getByRole('region', { name: 'Resumen financiero' });
  expect(within(resumen).getByText('Balance neto').parentElement.querySelector('strong').textContent).toBe('- US$ 165.00');
  expect(leerCategorias().Servicios.querySelector('dd').textContent).toBe('- US$ 165.00');
});
