import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Facturacion from './Facturacion';

const mocks = vi.hoisted(() => ({ datos: vi.fn(), guardarDatos: vi.fn(), guardarSerie: vi.fn(), facturas: vi.fn(), anular: vi.fn() }));
vi.mock('../../../services/api', () => ({ fiscalApi: mocks }));

const serie = { sucursalId: 's1', sucursal: 'Centro', serie: null, autorizacion: null, desde: null, hasta: null, siguiente: null, vence: null, quedan: 0, aviso: 'Sin numeración' };
const datos = {
  razonSocial: 'Ejemplo S.A.', identificacion: 'J000', direccion: 'Calle 1', telefono: '', nombreImpuesto: 'IVA', leyenda: '', contador: '',
  revisadoEn: null, revisadoPor: null,
};
const factura = { id: 'f1', serie: 'A', numero: 12, cliente: 'Ana', total: 100, moneda: 'NIO', emitidaEn: '2026-12-20T15:00:00Z', emitidaPor: 'caja@ejemplo.test', anuladaEn: null };

describe('facturación', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.datos.mockResolvedValue({ datos, series: [serie] });
    mocks.guardarDatos.mockResolvedValue({ datos: { ...datos, contador: 'Luz', revisadoEn: '2026-12-20T15:00:00Z', revisadoPor: 'admin@ejemplo.test' }, series: [serie] });
    mocks.guardarSerie.mockResolvedValue({ datos, series: [{ ...serie, serie: 'A', autorizacion: 'AUT-1', desde: 1, hasta: 100, siguiente: 1, quedan: 100, aviso: null }] });
    mocks.facturas.mockResolvedValue([factura]);
    mocks.anular.mockResolvedValue({});
  });

  it('está apagada hasta que un contador la revisa, y pide su nombre', async () => {
    render(<Facturacion />);
    expect(await screen.findByText('Apagada.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('checkbox'));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y activar' }));
    expect(await screen.findByText('Escribe quién los revisó.')).toBeInTheDocument();
    expect(mocks.guardarDatos).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Contador que revisó'), { target: { value: 'Luz' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y activar' }));
    expect(await screen.findByText('Activa.')).toBeInTheDocument();
    expect(mocks.guardarDatos).toHaveBeenCalledWith(expect.objectContaining({ razonSocial: 'Ejemplo S.A.', contador: 'Luz', revisado: true }));
  });

  it('guarda la numeración de una sucursal con números, no con texto', async () => {
    render(<Facturacion />);
    fireEvent.click(await screen.findByRole('button', { name: 'Cambiar la numeración de Centro' }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar numeración' }));
    expect(await screen.findByText('Escribe la autorización y desde qué número hasta cuál.')).toBeInTheDocument();

    for (const [campo, valor] of [['Número de autorización', 'AUT-1'], [/^Serie/, 'A'], ['Desde el número', '1'], ['Hasta el número', '100']]) {
      fireEvent.change(screen.getByLabelText(campo), { target: { value: valor } });
    }
    fireEvent.click(screen.getByRole('button', { name: 'Guardar numeración' }));
    await waitFor(() => expect(mocks.guardarSerie).toHaveBeenCalledWith('s1', { serie: 'A', autorizacion: 'AUT-1', desde: 1, hasta: 100, siguiente: null, vence: null }));
    expect(await screen.findByText('Numeración de Centro guardada.')).toBeInTheDocument();
  });

  it('pide las facturas del mes entero y anula con motivo', async () => {
    render(<Facturacion />);
    fireEvent.change(await screen.findByLabelText('Mes'), { target: { value: '2026-02' } });
    await waitFor(() => expect(mocks.facturas).toHaveBeenLastCalledWith('2026-02-01', '2026-02-28'));
    fireEvent.click(await screen.findByRole('button', { name: 'Anular la factura A-0000012' }));
    fireEvent.change(screen.getByLabelText(/^Motivo/), { target: { value: 'RUC equivocado' } });
    fireEvent.click(screen.getByRole('button', { name: 'Anular factura' }));
    await waitFor(() => expect(mocks.anular).toHaveBeenCalledWith('f1', 'RUC equivocado'));
  });
});
