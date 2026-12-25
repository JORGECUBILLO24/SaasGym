import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CuentasBancarias from './CuentasBancarias';

const api = vi.hoisted(() => ({ listar: vi.fn(), crear: vi.fn(), actualizar: vi.fn(), desactivar: vi.fn() }));
vi.mock('../services/api', () => ({ cuentasBancariasApi: api }));

const CUENTA = { id: 'b1', banco: 'Banco de ejemplo', tipoCuenta: 'Ahorro', numeroCuenta: '123456', titular: 'Gimnasio', moneda: 'NIO', activa: true, enlacePago: 'https://pagos.ejemplo.test/gimnasio' };

describe('enlace para pagar con tarjeta', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.listar.mockResolvedValue([CUENTA]);
    api.actualizar.mockResolvedValue(CUENTA);
  });

  it('se ve en la cuenta, y vaciarlo lo quita', async () => {
    render(<CuentasBancarias />);
    expect(await screen.findByText(/Con tarjeta: https:\/\/pagos.ejemplo.test/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Editar cuenta Banco de ejemplo' }));
    const campo = screen.getByRole('textbox', { name: /Enlace para pagar con tarjeta/ });
    expect(campo).toHaveValue(CUENTA.enlacePago);
    fireEvent.change(campo, { target: { value: '  ' } });
    fireEvent.submit(campo.closest('form'));
    await waitFor(() => expect(api.actualizar).toHaveBeenCalledWith('b1', expect.objectContaining({ enlacePago: null })));
  });
});
