import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import VentaProductosCompartida from './VentaProductosCompartida';

const mocks = vi.hoisted(() => ({ productos: vi.fn(), vender: vi.fn() }));

vi.mock('../utils/configuracionApp', async (original) => ({
  ...(await original()),
  useConfiguracionApp: () => ({ currency: 'NIO' }),
}));

vi.mock('../services/api', async (original) => ({
  ...(await original()),
  inventarioApi: { listar: mocks.productos },
  sociosApi: { listar: vi.fn(() => Promise.resolve([])) },
  sucursalesApi: { listar: vi.fn(() => Promise.resolve([{ id: 's1', nombre: 'Centro' }])) },
  ventasApi: { listarProductos: vi.fn(() => Promise.resolve([])), venderProducto: mocks.vender },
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

    expect(acercar).toHaveBeenCalledWith({ block: 'nearest' });
    delete Element.prototype.scrollIntoView;
  });
});
