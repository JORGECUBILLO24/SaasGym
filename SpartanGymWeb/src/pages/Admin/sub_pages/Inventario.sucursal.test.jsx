import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import Inventario from './Inventario';
import { SucursalProvider, useSucursalGlobal } from '../../../context/SucursalContext';

vi.mock('../../../utils/configuracionApp', () => ({
  MONEDAS_DISPONIBLES: [{ codigo: 'NIO', simbolo: 'C$' }, { codigo: 'USD', simbolo: '$' }],
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  formatearMoneda: (valor) => `C$ ${valor}`,
}));
vi.mock('../../../services/api', () => ({
  ajusteStockApi: {},
  inventarioApi: {
    listar: () => Promise.resolve([
      { id: 'p1', nombre: 'Agua Centro', categoria: 'Bebidas', precio: 20, stock: 9, sucursalId: 's1' },
      { id: 'p2', nombre: 'Agua Masaya', categoria: 'Bebidas', precio: 20, stock: 9, sucursalId: 's2' },
    ]),
  },
  sucursalesApi: { listar: () => Promise.resolve([{ id: 's1', nombre: 'Centro' }, { id: 's2', nombre: 'Masaya' }]) },
}));

const Mando = () => {
  const { setSucursalActivaId } = useSucursalGlobal();
  return <button type="button" onClick={() => setSucursalActivaId('s2')}>Elegir Masaya</button>;
};

beforeEach(() => localStorage.clear());

it('al elegir una sucursal se ven solo sus productos, sin tener que buscar', async () => {
  render(<SucursalProvider><Mando /><Inventario /></SucursalProvider>);
  expect(await screen.findByText(/2 productos/)).toBeInTheDocument();
  expect(screen.queryByText('Agua Centro')).not.toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: 'Elegir Masaya' }));
  expect(screen.getByRole('heading', { name: 'Productos de Masaya' })).toBeInTheDocument();
  expect(screen.getByText('Agua Masaya')).toBeInTheDocument();
  expect(screen.queryByText('Agua Centro')).not.toBeInTheDocument();
});
