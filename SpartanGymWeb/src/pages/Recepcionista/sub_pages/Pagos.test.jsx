import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Pagos from './Pagos';

const mocks = vi.hoisted(() => ({
  renovar: vi.fn(),
  pagos: vi.fn(),
  listarSocios: vi.fn(),
  tipos: vi.fn(),
  ficha: vi.fn(),
}));

vi.mock('../../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  formatearMoneda: (valor) => `C$ ${valor}`,
}));

vi.mock('../../../components/TransferenciasPendientes', () => ({ default: () => null }));

vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => nombre,
  membresiasApi: { tipos: mocks.tipos },
  operacionApi: { pagos: mocks.pagos },
  pagosApi: { renovar: mocks.renovar },
  sociosApi: { listar: mocks.listarSocios, ficha: mocks.ficha },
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
    mocks.ficha.mockResolvedValue({ racha: { racha: 2, alcanzadas: [] } });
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
      }, expect.any(String));
    });
  });

  it('si no hubo respuesta, reintentar manda la misma clave', async () => {
    mocks.renovar.mockRejectedValueOnce(new Error('No hubo respuesta del servidor.')).mockResolvedValue({});
    render(<Pagos />);
    const selects = await screen.findAllByRole('combobox');
    fireEvent.change(selects[0], { target: { value: 'socio-1' } });

    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));
    await screen.findByText('No hubo respuesta del servidor.');
    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));
    await waitFor(() => expect(mocks.renovar).toHaveBeenCalledTimes(2));

    expect(mocks.renovar.mock.calls[1]).toEqual(mocks.renovar.mock.calls[0]);
    expect(mocks.renovar.mock.calls[0][1]).toEqual(expect.any(String));
  });

  it('avisa del descuento por racha antes de cobrar y confirma lo cobrado', async () => {
    mocks.ficha.mockResolvedValue({
      racha: {
        racha: 16,
        alcanzadas: [
          { id: 'r1', dias: 7, titulo: 'Batido gratis', tipo: 'PREMIO', porcentaje: null },
          { id: 'r2', dias: 10, titulo: '5 % en tu mensualidad', tipo: 'DESCUENTO', porcentaje: 5 },
          { id: 'r3', dias: 15, titulo: '10 % en tu mensualidad', tipo: 'DESCUENTO', porcentaje: 10 },
        ],
      },
    });
    mocks.renovar.mockResolvedValue({ total: 18, precioLista: 20, descuento: 2, descuentoPorcentaje: 10 });
    render(<Pagos />);

    const selects = await screen.findAllByRole('combobox');
    fireEvent.change(selects[0], { target: { value: 'socio-1' } });

    const aviso = await screen.findByRole('status', { name: 'Descuento por racha' });
    expect(aviso).toHaveTextContent('Descuento por racha: 10 % (10 % en tu mensualidad).');
    expect(aviso).toHaveTextContent('Se cobrará C$ 18 en vez de C$ 20.');

    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));
    expect(await screen.findByText(/Se aplicó el descuento por racha: cobrado C\$ 18 en vez de C\$ 20/)).toBeInTheDocument();
  });

  describe('el plan al elegir socio', () => {
    const elegir = async () => {
      mocks.listarSocios.mockResolvedValue([
        { id: 'socio-1', nombres: 'Ana', apellidos: 'López', tipoMembresiaSiguienteId: 2 },
        { id: 'socio-2', nombres: 'Luis', apellidos: 'Mora' },
      ]);
      render(<Pagos />);
      await screen.findByRole('option', { name: 'Luis Mora' });
      return screen.getAllByRole('combobox');
    };

    it('conserva el plan que ya se había elegido', async () => {
      const [socio, plan] = await elegir();
      fireEvent.change(plan, { target: { value: '1' } });
      fireEvent.change(socio, { target: { value: 'socio-2' } });
      expect(plan).toHaveValue('1');
    });

    it('el plan que pidió un socio no se le queda al siguiente', async () => {
      const [socio, plan] = await elegir();
      fireEvent.change(socio, { target: { value: 'socio-1' } });
      expect(plan).toHaveValue('2');
      fireEvent.change(socio, { target: { value: 'socio-2' } });
      expect(plan).toHaveValue('');
    });
  });

  it('si el pago entra pero la lista no se actualiza, no parece que falló el cobro', async () => {
    render(<Pagos />);
    const [socio] = await screen.findAllByRole('combobox');
    await screen.findByRole('option', { name: 'Ana López' });
    fireEvent.change(socio, { target: { value: 'socio-1' } });
    mocks.pagos.mockRejectedValue(new TypeError('Failed to fetch'));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));

    expect(await screen.findByText(/Pago registrado y membresía renovada\..*No hace falta repetirlo/)).toBeInTheDocument();
    expect(screen.queryByText('Failed to fetch')).not.toBeInTheDocument();
  });

  it('si «Actualizar» falla, lo dice', async () => {
    render(<Pagos />);
    await screen.findByRole('option', { name: 'Ana López' });
    mocks.pagos.mockRejectedValue(new TypeError('Failed to fetch'));
    fireEvent.click(screen.getByRole('button', { name: 'Actualizar' }));
    expect(await screen.findByText('No se pudieron actualizar los pagos.')).toBeInTheDocument();
  });

  it('cada pago del historial dice si está confirmado o pendiente', async () => {
    mocks.pagos.mockResolvedValue([
      { id: 'a', socio: 'Socio a', monto: 10, estado: 'Confirmado', metodoPago: 'Efectivo' },
      { id: 'b', socio: 'Socio b', monto: 20, estado: 'pendiente', metodoPago: 'Transferencia' },
    ]);
    render(<Pagos />);

    const fila = async (socio) => within((await screen.findByText(socio)).closest('tr'));
    expect((await fila('Socio a')).getByText('Confirmado')).toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Estado' })).toBeInTheDocument();
    expect((await fila('Socio b')).getByText('Pendiente')).toBeInTheDocument();
  });

  it('el resumen muestra a quién, qué y cuánto antes de guardar', async () => {
    mocks.ficha.mockResolvedValue({ racha: { alcanzadas: [{ id: 'r1', dias: 15, titulo: 'Racha', tipo: 'DESCUENTO', porcentaje: 10 }] } });
    render(<Pagos />);
    const [socio] = await screen.findAllByRole('combobox');
    await screen.findByRole('option', { name: 'Ana López' });
    const resumen = within(screen.getByRole('region', { name: 'Revisa antes de guardar' }));
    expect(resumen.getAllByText('Falta elegir')).toHaveLength(2);

    fireEvent.change(socio, { target: { value: 'socio-1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Tarjeta' }));
    expect(await resumen.findByText('C$ 18')).toBeInTheDocument();
    expect(resumen.getByText('Ana López')).toBeInTheDocument();
    expect(resumen.getByText('Plan Plus')).toBeInTheDocument();

    fireEvent.click(resumen.getByRole('button', { name: 'Guardar pago' }));
    await waitFor(() => expect(mocks.renovar).toHaveBeenCalledWith(
      { idSocio: 'socio-1', idTipoMembresia: 2, metodoPago: 'Tarjeta' }, expect.any(String),
    ));
  });

  it('al cambiar de socio no arrastra el descuento del anterior', async () => {
    mocks.listarSocios.mockResolvedValue([{ id: 's1', nombres: 'Ana', apellidos: 'López' }, { id: 's2', nombres: 'Luis', apellidos: 'Mora' }]);
    mocks.ficha.mockResolvedValueOnce({ racha: { alcanzadas: [{ id: 'r1', dias: 15, titulo: 'Racha', tipo: 'DESCUENTO', porcentaje: 10 }] } })
      .mockReturnValue(new Promise(() => {}));
    render(<Pagos />);
    const [socio] = await screen.findAllByRole('combobox');
    await screen.findByRole('option', { name: 'Luis Mora' });
    fireEvent.change(socio, { target: { value: 's1' } });
    await screen.findByRole('status', { name: 'Descuento por racha' });

    fireEvent.change(socio, { target: { value: 's2' } });
    expect(screen.queryByRole('status', { name: 'Descuento por racha' })).not.toBeInTheDocument();
    expect(screen.getByText('Revisando si tiene descuento por racha…')).toBeInTheDocument();
  });

  describe('total recaudado', () => {
    const pago = (id, monto, estado) => ({ id, socio: `Socio ${id}`, monto, estado, metodoPago: 'Efectivo' });
    const tarjeta = async (titulo) => within((await screen.findByText(titulo)).parentElement);

    it('suma solo los confirmados y muestra aparte los pendientes con su monto', async () => {
      mocks.pagos.mockResolvedValue([
        pago('a', 100.5, 'Confirmado'), pago('b', 40, 'Pendiente'), pago('c', 9.5, 'Confirmado'), pago('d', 25.25, 'Pendiente'),
      ]);
      render(<Pagos />);
      await screen.findByText('Socio a');

      const recaudado = await tarjeta('Total recaudado');
      expect(recaudado.getByText('C$ 110')).toBeInTheDocument();
      expect(recaudado.getByText('2 pagos confirmados')).toBeInTheDocument();
      const pendiente = await tarjeta('Pendiente de confirmar');
      expect(pendiente.getByText('C$ 65.25')).toBeInTheDocument();
      expect(pendiente.getByText('2 pagos')).toBeInTheDocument();
    });

    it('si todos están pendientes, lo recaudado es cero', async () => {
      mocks.pagos.mockResolvedValue([pago('a', 100, 'Pendiente')]);
      render(<Pagos />);
      await screen.findByText('Socio a');

      const recaudado = await tarjeta('Total recaudado');
      expect(recaudado.getByText('C$ 0')).toBeInTheDocument();
      expect(recaudado.getByText('0 pagos confirmados')).toBeInTheDocument();
      const pendiente = await tarjeta('Pendiente de confirmar');
      expect(pendiente.getByText('C$ 100')).toBeInTheDocument();
      expect(pendiente.getByText('1 pago')).toBeInTheDocument();
    });

    it('sin pendientes no aparece esa tarjeta, haya pagos o no', async () => {
      mocks.pagos.mockResolvedValue([pago('a', 100, 'Confirmado')]);
      const { unmount } = render(<Pagos />);
      await screen.findByText('Socio a');
      expect((await tarjeta('Total recaudado')).getByText('1 pago confirmado')).toBeInTheDocument();
      expect(screen.queryByText('Pendiente de confirmar')).not.toBeInTheDocument();
      unmount();

      mocks.pagos.mockResolvedValue([]);
      render(<Pagos />);
      await screen.findByRole('option', { name: 'Ana López' });
      const recaudado = await tarjeta('Total recaudado');
      expect(recaudado.getByText('C$ 0')).toBeInTheDocument();
      expect(recaudado.getByText('0 pagos confirmados')).toBeInTheDocument();
      expect(screen.queryByText('Pendiente de confirmar')).not.toBeInTheDocument();
    });
  });

  it('si ese cobro ya estaba guardado, avisa que no se cobró otra vez', async () => {
    mocks.renovar.mockResolvedValue({ repetido: true });
    render(<Pagos />);
    const selects = await screen.findAllByRole('combobox');
    fireEvent.change(selects[0], { target: { value: 'socio-1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));

    expect(await screen.findByText(/Ese cobro ya estaba guardado: no se cobró otra vez\./)).toBeInTheDocument();
  });

  it('lleva el aviso a la vista, que en el teléfono queda muy arriba del botón', async () => {
    const acercar = vi.fn();
    Element.prototype.scrollIntoView = acercar;
    mocks.renovar.mockRejectedValueOnce(new Error('No hubo respuesta del servidor.'));
    render(<Pagos />);
    const selects = await screen.findAllByRole('combobox');
    fireEvent.change(selects[0], { target: { value: 'socio-1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar pago' }));
    await screen.findByText('No hubo respuesta del servidor.');

    await waitFor(() => expect(acercar).toHaveBeenCalledWith({ block: 'nearest' }));
    delete Element.prototype.scrollIntoView;
  });
});
