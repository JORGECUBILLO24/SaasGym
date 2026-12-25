import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, expect, it, vi } from 'vitest';
import CompararSucursales from './CompararSucursales';
import { reportesApi } from '../services/api';

vi.mock('../services/api', () => ({ reportesApi: { deSucursal: vi.fn() } }));

const SUCURSALES = [{ id: 's1', nombre: 'Centro' }, { id: 's2', nombre: 'Masaya' }];
const mostrar = (props) => render(
  <CompararSucursales sucursales={SUCURSALES} stockBajo={{ s1: 2 }} formatearMonto={(v) => `C$ ${v}`} onElegir={() => {}} {...props} />,
);
const fila = async (nombre) => within((await screen.findByText(nombre)).closest('tr'));

beforeEach(() => vi.clearAllMocks());

it('cada fila lleva las cifras de su sucursal y se puede abrir', async () => {
  reportesApi.deSucursal.mockImplementation(async (id) => (id === 's1'
    ? { ingresosMes: 900, variacionIngresos: 12, sociosActivos: 14 }
    : { ingresosMes: 400, variacionIngresos: -5, sociosActivos: 6 }));
  const onElegir = vi.fn();
  mostrar({ onElegir });

  const centro = await fila('Centro');
  expect(centro.getByText('C$ 900')).toBeInTheDocument();
  expect(centro.getByText('+12 %')).toBeInTheDocument();
  expect(centro.getByText('2')).toBeInTheDocument();
  const masaya = await fila('Masaya');
  expect(masaya.getByText('−5 %')).toBeInTheDocument();
  expect(masaya.getByText('0')).toBeInTheDocument();

  await userEvent.click(masaya.getByRole('button', { name: 'Ver solo Masaya' }));
  expect(onElegir).toHaveBeenCalledWith('s2');
});

it('si una sucursal falla, las demás se siguen viendo', async () => {
  reportesApi.deSucursal.mockImplementation(async (id) => {
    if (id === 's2') throw new Error('sin red');
    return { ingresosMes: 900, variacionIngresos: null, sociosActivos: 14 };
  });
  mostrar();

  expect((await fila('Centro')).getByText('C$ 900')).toBeInTheDocument();
  expect((await fila('Masaya')).getAllByText('No se pudo cargar').length).toBeGreaterThan(0);
});
