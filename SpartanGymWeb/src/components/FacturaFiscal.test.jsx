import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ModulosProvider } from '../context/ModulosContext';
import { htmlFacturaFiscal } from '../utils/facturaFiscal';
import BotonFacturaFiscal from './FacturaFiscal';

const mocks = vi.hoisted(() => ({ activa: vi.fn(), cobro: vi.fn(), emitir: vi.fn(), mio: vi.fn(), modulos: vi.fn() }));
vi.mock('../services/api', () => ({ fiscalApi: mocks, puestosApi: { mio: mocks.mio }, suscripcionApi: { modulos: mocks.modulos } }));

const factura = {
  id: 'f1', serie: 'A', numero: 12, autorizacion: 'AUT-1', cliente: 'Ana <b>Ruiz</b>', clienteIdentificacion: '', metodoPago: 'Efectivo', moneda: 'NIO',
  subtotal: 100, impuesto: 15, total: 115, emitidaEn: '2026-12-20T15:00:00Z', anuladaEn: null, referencia: 'REC-1',
  lineas: [{ descripcion: 'Mensual', cantidad: 1, precio: 100, total: 100 }],
  emisor: { razonSocial: 'Ejemplo S.A.', identificacion: 'J000', direccion: 'Calle 1', sucursal: 'Centro', nombreImpuesto: 'IVA', rangoDesde: 1, rangoHasta: 100, vence: '2027-03-15' },
};
const abrir = () => render(<ModulosProvider><BotonFacturaFiscal cobro={{ pagoId: 'p1' }} de="el cobro de Ana" /></ModulosProvider>);
const BOTON = 'Factura fiscal de el cobro de Ana';

describe('factura fiscal de un cobro', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.activa.mockResolvedValue({ activa: true });
    mocks.mio.mockResolvedValue({ todo: true, puesto: null, permisos: [] });
    mocks.modulos.mockResolvedValue({ modulos: [] });
    mocks.cobro.mockResolvedValue({ sePuede: true, motivo: null, cliente: 'Ana', clienteIdentificacion: '', factura: null });
    mocks.emitir.mockResolvedValue(factura);
  });

  it('emite a nombre de quien se escriba y deja imprimirla', async () => {
    abrir();
    fireEvent.click(await screen.findByRole('button', { name: BOTON }));
    fireEvent.change(await screen.findByLabelText(/RUC o cédula/), { target: { value: 'J111' } });
    fireEvent.click(screen.getByRole('button', { name: 'Emitir factura' }));
    expect(await screen.findByRole('dialog', { name: 'Factura A-0000012' })).toBeInTheDocument();
    expect(mocks.emitir).toHaveBeenCalledWith({ pagoId: 'p1', cliente: 'Ana', clienteIdentificacion: 'J111' });
    expect(screen.getByRole('button', { name: 'Imprimir' })).toBeInTheDocument();
  });

  it('si no se puede facturar, dice por qué', async () => {
    mocks.cobro.mockResolvedValue({ sePuede: false, motivo: 'Se acabaron los números.', factura: null });
    abrir();
    fireEvent.click(await screen.findByRole('button', { name: BOTON }));
    expect(await screen.findByText('Se acabaron los números.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Emitir factura' })).not.toBeInTheDocument();
  });

  it('no se ve si el gimnasio no factura o si el puesto no lo deja', async () => {
    mocks.activa.mockResolvedValue({ activa: false });
    const { unmount } = abrir();
    await waitFor(() => expect(mocks.activa).toHaveBeenCalled());
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    unmount();

    mocks.activa.mockResolvedValue({ activa: true });
    mocks.mio.mockResolvedValue({ todo: false, puesto: 'Cajera', permisos: ['COBRAR'] });
    abrir();
    await waitFor(() => expect(screen.queryByRole('button')).not.toBeInTheDocument());
  });

  it('la impresa lleva numeración y autorización, y no deja pasar HTML', () => {
    const html = htmlFacturaFiscal(factura);
    expect(html).toContain('A-0000012');
    expect(html).toContain('Autorización AUT-1, del 1 al 100, vence el 15 mar 2027');
    expect(html).toContain('Ana &lt;b&gt;Ruiz&lt;/b&gt;');
    expect(html).not.toContain('ANULADA');
    expect(htmlFacturaFiscal({ ...factura, anuladaEn: '2026-12-21T15:00:00Z' })).toContain('ANULADA');
  });
});
