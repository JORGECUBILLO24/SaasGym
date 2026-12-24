import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CuentasBancarias from './CuentasBancarias';
import TransferenciasPendientes from './TransferenciasPendientes';
import ValidarPedido from './ValidarPedido';

const api = vi.hoisted(() => ({
  cuentasListar: vi.fn(), cuentasDesactivar: vi.fn(),
  transferenciasListar: vi.fn(), aprobar: vi.fn(), rechazar: vi.fn(),
  buscarPedido: vi.fn(), cancelarPedido: vi.fn(),
}));

vi.mock('../services/api', () => ({
  cuentasBancariasApi: { listar: api.cuentasListar, desactivar: api.cuentasDesactivar },
  transferenciasApi: { listar: api.transferenciasListar, aprobar: api.aprobar, rechazar: api.rechazar },
  ventasApi: { buscarPedido: api.buscarPedido, cancelarPedido: api.cancelarPedido },
}));

const SOLICITUD = {
  id: 't1', socio: 'Socia Prueba', tipoMembresia: 'Mensual', monto: 900, banco: 'Banco Ejemplo', tipoCuenta: 'Ahorro',
  moneda: 'NIO', numeroCuenta: '000111', referencia: 'REF-1', fechaCreacion: '2026-12-01T10:00:00',
};

describe('confirmaciones con el diálogo propio, sin las ventanas del navegador', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.stubGlobal('confirm', vi.fn(() => { throw new Error('no debe usarse window.confirm'); }));
    vi.stubGlobal('prompt', vi.fn(() => { throw new Error('no debe usarse window.prompt'); }));
    api.cuentasListar.mockResolvedValue([{ id: 'c1', banco: 'Banco Ejemplo', tipoCuenta: 'Ahorro', numeroCuenta: '000111', titular: 'Gimnasio Ejemplo', moneda: 'NIO', activa: true }]);
    api.cuentasDesactivar.mockResolvedValue({});
    api.transferenciasListar.mockResolvedValue([SOLICITUD]);
    api.aprobar.mockResolvedValue({});
    api.rechazar.mockResolvedValue({});
  });

  it('cuentas: pregunta antes de ocultar, y Cancelar no toca la API', async () => {
    render(<CuentasBancarias />);
    fireEvent.click(await screen.findByRole('button', { name: 'Ocultar cuenta Banco Ejemplo' }));
    const dialogo = screen.getByRole('dialog', { name: '¿Ocultar esta cuenta?' });
    expect(dialogo).toHaveTextContent('Banco Ejemplo 000111');

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));
    expect(api.cuentasDesactivar).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Ocultar cuenta Banco Ejemplo' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    await waitFor(() => expect(api.cuentasDesactivar).toHaveBeenCalledWith('c1'));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('transferencias: aprobar muestra el dato que hay que revisar en el banco', async () => {
    const onAprobada = vi.fn();
    render(<TransferenciasPendientes onAprobada={onAprobada} />);
    fireEvent.click(await screen.findByRole('button', { name: /Aprobar/ }));
    const dialogo = screen.getByRole('dialog', { name: '¿Llegó esta transferencia?' });
    expect(dialogo).toHaveTextContent('REF-1');
    expect(dialogo).toHaveTextContent('Banco Ejemplo');

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Sí, aprobar' }));
    await waitFor(() => expect(onAprobada).toHaveBeenCalledOnce());
    expect(api.aprobar).toHaveBeenCalledWith('t1', expect.any(String));
    expect(await screen.findByText('Membresía de Socia Prueba activada.')).toBeInTheDocument();
  });

  it('transferencias: rechazar pide el motivo y manda el mismo texto de siempre si no se cambia', async () => {
    render(<TransferenciasPendientes />);
    fireEvent.click(await screen.findByRole('button', { name: /Rechazar/ }));
    const dialogo = screen.getByRole('dialog', { name: 'Rechazar la transferencia' });
    expect(within(dialogo).getByLabelText(/Motivo/)).toHaveValue('No encontramos la transferencia en el banco');

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Rechazar' }));
    await waitFor(() => expect(api.rechazar).toHaveBeenCalledWith('t1', 'No encontramos la transferencia en el banco'));
  });

  it('pedidos: cancelar avisa que los productos vuelven al inventario', async () => {
    const pedido = { codigoPedido: 'P-EJEMPLO', estado: 'Pendiente', metodoPago: 'Efectivo', total: 100, detalles: [], clienteNombre: 'Socia Prueba', sucursal: 'Central' };
    api.buscarPedido.mockResolvedValue(pedido);
    api.cancelarPedido.mockResolvedValue({ ...pedido, estado: 'Cancelada' });
    render(<ValidarPedido formatearMonto={(n) => String(n)} />);
    fireEvent.change(screen.getByLabelText('Código del pedido'), { target: { value: 'p-ejemplo' } });
    fireEvent.click(screen.getByRole('button', { name: /Buscar/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'Cancelar pedido' }));

    const dialogo = screen.getByRole('dialog', { name: '¿Cancelar el pedido P-EJEMPLO?' });
    expect(dialogo).toHaveTextContent('Los productos vuelven al inventario.');
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Volver' }));
    expect(api.cancelarPedido).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Cancelar pedido' }));
    fireEvent.click(screen.getByRole('button', { name: 'Sí, cancelar pedido' }));
    await waitFor(() => expect(api.cancelarPedido).toHaveBeenCalledWith('P-EJEMPLO'));
  });
});
