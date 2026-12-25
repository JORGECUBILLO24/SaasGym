import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Inicio from './Inicio';

const api = vi.hoisted(() => ({ inicioRecepcion: vi.fn() }));

vi.mock('../../../services/api', () => ({ operacionApi: api }));
vi.mock('../../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  formatearMoneda: (valor) => `C$ ${Number(valor).toFixed(2)}`,
}));

const pago = (id, monto, estado) => ({ id, socio: `Socio ${id}`, monto, estado, fechaTransaccion: '2026-12-01T10:00:00' });

const abrir = async (pagosRecientes) => {
  api.inicioRecepcion.mockResolvedValue({ sociosActivos: 5, pagosRecientes, proximosVencimientos: [] });
  render(
    <MemoryRouter initialEntries={['/recepcion']}>
      <Routes>
        <Route path="/recepcion" element={<Inicio />} />
        <Route path="/recepcion/check-in" element={<p>Pantalla de check-in</p>} />
      </Routes>
    </MemoryRouter>,
  );
  await screen.findByText('5');
};
const tarjetaPagos = () => within(screen.getByRole('button', { name: /Últimos 8 pagos/ }));
const fila = (nombre) => within(screen.getByText(nombre).closest('tr'));

beforeEach(() => vi.clearAllMocks());

describe('inicio de recepción: últimos 8 pagos', () => {
  it('suma solo los confirmados y dice cuántos quedaron fuera', async () => {
    await abrir([pago('A', 100.5, 'Confirmado'), pago('B', 40, 'Pendiente'), pago('C', 9.5, 'Confirmado')]);

    expect(tarjetaPagos().getByText('C$ 110.00')).toBeInTheDocument();
    expect(tarjetaPagos().getByText('2 confirmados, sin sumar 1 pendiente')).toBeInTheDocument();
  });

  it('si todos están pendientes no muestra nada cobrado', async () => {
    await abrir([pago('A', 100, 'Pendiente'), pago('B', 40, 'Pendiente')]);

    expect(tarjetaPagos().getByText('C$ 0.00')).toBeInTheDocument();
    expect(tarjetaPagos().getByText('0 confirmados, sin sumar 2 pendientes')).toBeInTheDocument();
  });

  it('sin pagos muestra cero, no un hueco', async () => {
    await abrir([]);

    expect(tarjetaPagos().getByText('C$ 0.00')).toBeInTheDocument();
    expect(tarjetaPagos().getByText('0 confirmados')).toBeInTheDocument();
    expect(screen.getByText('No hay pagos registrados.')).toBeInTheDocument();
  });

  it('cada fila muestra el estado que mandó la API', async () => {
    await abrir([pago('A', 100, 'Confirmado'), pago('B', 40, 'Pendiente')]);

    expect(fila('Socio A').getByText('Confirmado')).toHaveClass('text-ok');
    expect(fila('Socio B').getByText('Pendiente')).toHaveClass('text-aviso');
    expect(screen.queryByText('Pagado')).not.toBeInTheDocument();
  });
});

describe('inicio de recepción: sin datos inventados', () => {
  it('no cuenta los pagos como entradas y conserva el acceso al check-in', async () => {
    await abrir([pago('A', 1, 'Confirmado'), pago('B', 1, 'Confirmado'), pago('C', 1, 'Confirmado')]);

    const acceso = screen.getByRole('button', { name: /^Registrar check-in/ });
    expect(acceso).not.toHaveTextContent(/\d/);
    fireEvent.click(acceso);
    expect(screen.getByText('Pantalla de check-in')).toBeInTheDocument();
  });

  it('no anuncia estados fijos ni que se actualiza sola', async () => {
    await abrir([]);

    expect(screen.queryByText(/^(OK|Activa|100%|Turno|Caja)$/)).not.toBeInTheDocument();
    expect(screen.queryByText(/en vivo|App móvil valida/i)).not.toBeInTheDocument();
  });
});
