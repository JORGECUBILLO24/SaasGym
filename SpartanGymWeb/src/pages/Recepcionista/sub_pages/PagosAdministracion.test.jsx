import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Pagos from './Pagos';

// Membresías > Renovaciones en administración: la misma pantalla de recepción, con el buscador
// de socios y la factura que antes estaban dentro de Finanzas.
const mocks = vi.hoisted(() => ({
  renovar: vi.fn(), pagos: vi.fn(), listarSocios: vi.fn(), tipos: vi.fn(), ficha: vi.fn(), anular: vi.fn(),
}));

vi.mock('../../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  formatearMoneda: (valor) => `C$ ${valor}`,
}));

vi.mock('../../../components/TransferenciasPendientes', () => ({ default: () => <p>Transferencias por confirmar</p> }));

vi.mock('../../../components/FacturaMembresia', () => ({
  FacturaMembresiaModal: ({ factura, onClose }) => (
    <div role="dialog" aria-label="Factura de membresía">
      {factura.numeroFactura}
      <button type="button" onClick={onClose}>Cerrar factura</button>
    </div>
  ),
  FacturaMembresiaResumen: ({ factura, onAbrir }) => (
    <button type="button" onClick={onAbrir}>Ver factura {factura.numeroFactura}</button>
  ),
  descargarFacturaMembresiaPdf: vi.fn(),
  imprimirFacturaMembresia: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  membresiasApi: { tipos: mocks.tipos },
  operacionApi: { pagos: mocks.pagos },
  pagosApi: { renovar: mocks.renovar, anular: mocks.anular },
  sociosApi: { listar: mocks.listarSocios, ficha: mocks.ficha },
}));

beforeEach(() => {
  vi.clearAllMocks();
  mocks.pagos.mockResolvedValue([]);
  mocks.listarSocios.mockResolvedValue([
    { id: 'socio-1', nombres: 'Ana', apellidos: 'Demo', tipoMembresiaSiguienteId: 2, tipoMembresiaSiguiente: 'Plan Plus' },
  ]);
  mocks.tipos.mockResolvedValue([{ id: 1, nombre: 'Plan Base', precio: 10 }, { id: 2, nombre: 'Plan Plus', precio: 20 }]);
  mocks.renovar.mockResolvedValue({ numeroFactura: 'MEM-1', total: 20 });
  mocks.ficha.mockResolvedValue({ racha: { alcanzadas: [] } });
});

describe('anular un cobro', () => {
  const pago = { id: 'p1', socio: 'Ana Demo', monto: 20, metodoPago: 'Efectivo', estado: 'Confirmado', cobradoPor: 'recepcion@ejemplo.test' };

  it('enseña quién cobró y anula con el motivo escrito', async () => {
    mocks.pagos.mockResolvedValue([pago]);
    mocks.anular.mockResolvedValue({});
    render(<Pagos mostrarTransferencias={false} conBuscador conFactura puedeAnular />);

    expect(await screen.findByText('recepcion@ejemplo.test')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Anular el cobro de Ana Demo' }));
    await userEvent.type(screen.getByLabelText(/Motivo/), 'Plan equivocado');
    await userEvent.click(screen.getByRole('button', { name: 'Anular cobro' }));

    await waitFor(() => expect(mocks.anular).toHaveBeenCalledWith('p1', 'Plan equivocado', expect.any(String)));
    expect(await screen.findByText(/Cobro de Ana Demo anulado/)).toBeInTheDocument();
  });

  it('uno ya anulado enseña el motivo y no se vuelve a anular; recepción no tiene el botón', async () => {
    mocks.pagos.mockResolvedValue([{ ...pago, estado: 'Anulado', anuladoMotivo: 'Plan equivocado', anuladoPor: 'admin@ejemplo.test' }]);
    const { unmount } = render(<Pagos puedeAnular />);
    expect(await screen.findByText(/Plan equivocado · admin@ejemplo.test/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Anular/ })).not.toBeInTheDocument();
    unmount();

    mocks.pagos.mockResolvedValue([pago]);
    render(<Pagos />);
    await screen.findByText('recepcion@ejemplo.test');
    expect(screen.queryByRole('button', { name: /^Anular/ })).not.toBeInTheDocument();
  });
});

describe('renovaciones de administración', () => {
  it('busca al socio, renueva y entrega la factura', async () => {
    render(<Pagos mostrarTransferencias={false} conBuscador conFactura />);
    const guardar = screen.getByRole('button', { name: 'Guardar pago' });
    await waitFor(() => expect(mocks.listarSocios).toHaveBeenCalled());
    expect(guardar).toBeDisabled();

    await userEvent.type(screen.getByPlaceholderText('Escribe nombre, correo o teléfono'), 'ana');
    await userEvent.click(await screen.findByRole('option', { name: /Ana Demo/ }));
    expect(screen.getByRole('status')).toHaveTextContent('El socio pidió cambiar a Plan Plus');
    fireEvent.click(guardar);

    expect(await screen.findByRole('dialog', { name: 'Factura de membresía' })).toHaveTextContent('MEM-1');
    expect(mocks.renovar).toHaveBeenCalledWith({ idSocio: 'socio-1', idTipoMembresia: 2, metodoPago: 'Efectivo' }, expect.any(String));
    expect(screen.getByText(/Factura MEM-1 generada/)).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Cerrar factura' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Ver factura MEM-1' }));
    expect(screen.getByRole('dialog', { name: 'Factura de membresía' })).toBeInTheDocument();
  });

  it('se llama Renovaciones y no repite las transferencias, que tienen su pestaña', async () => {
    render(<Pagos mostrarTransferencias={false} conBuscador conFactura />);

    expect(screen.getByRole('heading', { name: 'Renovaciones' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Pagos de membresía' })).toBeInTheDocument();
    expect(screen.queryByText('Transferencias por confirmar')).not.toBeInTheDocument();
    await waitFor(() => expect(mocks.pagos).toHaveBeenCalled());
  });
});
