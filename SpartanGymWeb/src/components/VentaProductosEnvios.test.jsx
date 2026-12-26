import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import VentaProductosCompartida from './VentaProductosCompartida';

const mocks = vi.hoisted(() => ({ productos: vi.fn(), vender: vi.fn(), anular: vi.fn(), ventas: vi.fn() }));

vi.mock('../utils/configuracionApp', async (original) => ({
  ...(await original()),
  useConfiguracionApp: () => ({ currency: 'NIO' }),
}));

vi.mock('../services/api', async (original) => ({
  ...(await original()),
  inventarioApi: { listar: mocks.productos },
  sociosApi: { listar: vi.fn(() => Promise.resolve([])) },
  sucursalesApi: { listar: vi.fn(() => Promise.resolve([{ id: 's1', nombre: 'Centro' }])) },
  ventasApi: { listarProductos: mocks.ventas, venderProducto: mocks.vender, anular: mocks.anular },
}));

const AGUA = { id: 'p1', nombre: 'Agua', categoria: 'Bebidas', precio: 20, stock: 9, vendible: true };
const FACTURA = { numeroFactura: 'VTA-7', total: 20, detalles: [] };

const armarVenta = async () => {
  render(<VentaProductosCompartida mostrarPedidos={false} />);
  fireEvent.change(await screen.findByLabelText('Buscar producto o categoría'), { target: { value: 'agua' } });
  fireEvent.click(await screen.findByRole('button', { name: 'Añadir' }));
  fireEvent.click(screen.getByRole('button', { name: /^Abrir carrito/ }));
  fireEvent.click(screen.getByRole('button', { name: /eventual/i }));
  fireEvent.change(screen.getByLabelText('Cliente eventual'), { target: { value: 'Marta' } });
  fireEvent.change(screen.getByLabelText(/^Recibido/), { target: { value: '50' } });
};
const facturar = () => fireEvent.click(document.querySelector('.sales-submit-button'));

beforeEach(() => {
  vi.clearAllMocks();
  sessionStorage.clear();
  mocks.productos.mockResolvedValue([AGUA]);
  mocks.vender.mockResolvedValue(FACTURA);
  mocks.ventas.mockResolvedValue([]);
});

describe('anular una venta', () => {
  const venta = { id: 'v1', numeroFactura: 'FP-1', estado: 'Completada', total: 20, clienteNombre: 'Ana' };
  const abrir = async (puedeAnular = true) => {
    mocks.ventas.mockResolvedValue([venta]);
    render(<VentaProductosCompartida mostrarPedidos={false} puedeAnular={puedeAnular} />);
    await screen.findByText('FP-1');
  };

  it.each([[true, /volvieron al inventario/], [false, /corrige el stock a mano/]])('avisa del stock (devuelto: %s)', async (stockDevuelto, texto) => {
    mocks.anular.mockResolvedValue({ stockDevuelto });
    await abrir();
    fireEvent.click(screen.getByRole('button', { name: 'Anular la venta FP-1' }));
    fireEvent.change(screen.getByLabelText(/Motivo/), { target: { value: 'Se devolvió' } });
    fireEvent.click(screen.getByRole('button', { name: 'Anular venta' }));

    expect(await screen.findByText(texto)).toBeInTheDocument();
    expect(mocks.anular).toHaveBeenCalledWith('v1', 'Se devolvió', expect.any(String));
  });

  it('recepción no ve el botón', async () => {
    await abrir(false);
    expect(screen.queryByRole('button', { name: /^Anular/ })).not.toBeInTheDocument();
  });
});

describe('envíos repetidos en ventas', () => {
  it('corregir el nombre de un cliente eventual no abre otra venta: va con la misma clave', async () => {
    mocks.vender.mockRejectedValueOnce(new Error('No hubo respuesta del servidor.'));
    await armarVenta();
    facturar();
    await screen.findByText('No hubo respuesta del servidor.');

    fireEvent.change(screen.getByLabelText('Cliente eventual'), { target: { value: 'Martha' } });
    facturar();
    await waitFor(() => expect(mocks.vender).toHaveBeenCalledTimes(2));

    expect(mocks.vender.mock.calls[1][1]).toBe(mocks.vender.mock.calls[0][1]);
  });

  it('si la venta se guardó pero la lista no carga, no parece que falló', async () => {
    await armarVenta();
    mocks.productos.mockRejectedValue(new Error('No hubo respuesta del servidor.'));
    facturar();

    expect(await screen.findByText(/Factura VTA-7 generada correctamente\..*No hace falta repetirla\./)).toBeInTheDocument();
  });

  it('si esa venta ya estaba guardada, avisa que no se registró otra', async () => {
    mocks.vender.mockResolvedValue({ ...FACTURA, repetido: true });
    await armarVenta();
    facturar();

    expect(await screen.findByText(/Esa venta ya estaba guardada \(factura VTA-7\): no se registró otra\./)).toBeInTheDocument();
  });

  it('lleva el aviso a la vista', async () => {
    const acercar = vi.fn();
    Element.prototype.scrollIntoView = acercar;
    mocks.vender.mockRejectedValueOnce(new Error('No hubo respuesta del servidor.'));
    await armarVenta();
    facturar();
    await screen.findByText('No hubo respuesta del servidor.');

    await waitFor(() => expect(acercar).toHaveBeenCalledWith({ block: 'nearest' }));
    delete Element.prototype.scrollIntoView;
  });
});
