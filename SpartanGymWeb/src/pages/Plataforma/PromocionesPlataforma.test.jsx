import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PromocionesPlataforma from './PromocionesPlataforma';

const mocks = vi.hoisted(() => Object.fromEntries(['promociones', 'planes', 'crearPromocion', 'editarPromocion', 'eliminarPromocion'].map((nombre) => [nombre, vi.fn()])));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const PLANES = [
  { id: 'a', nombre: 'Uno', precio: 20, moneda: 'USD', activo: true, publico: true },
  { id: 'b', nombre: 'Especial', precio: 900, moneda: 'NIO', activo: true, publico: false },
];
const PROMOCION = { id: 'x', nombre: 'Apertura', tipo: 'PORCENTAJE', valor: 20, moneda: null, meses: 3, planId: 'a', plan: 'Uno', empiezaEl: null, terminaEl: '2020-01-31', publica: true, activa: true, gimnasios: 1 };

const abrir = async (promociones = [PROMOCION]) => {
  mocks.promociones.mockResolvedValue(promociones);
  mocks.planes.mockResolvedValue(PLANES);
  render(<PromocionesPlataforma />, { wrapper: MemoryRouter });
  await screen.findByRole('button', { name: 'Crear promoción' });
};
const dialogo = () => within(screen.getByRole('dialog'));
const escribir = (etiqueta, valor) => fireEvent.change(dialogo().getByLabelText(etiqueta), { target: { value: valor } });

describe('promociones', () => {
  beforeEach(() => vi.resetAllMocks());

  it('enseña cuánto rebaja, cuánto dura, a qué plan y si ya terminó', async () => {
    await abrir();
    const fila = screen.getByText('Apertura').closest('tr');
    expect(within(fila).getAllByRole('cell').slice(0, 7).map((celda) => celda.textContent))
      .toEqual(['AperturaTerminó', '20 %', '3 meses', 'Uno', 'Hasta el 31 ene 2020', 'Se anuncia', '1']);
  });

  it('crea una y enseña cómo queda el precio del plan', async () => {
    await abrir([]);
    mocks.crearPromocion.mockResolvedValue({});
    fireEvent.click(screen.getByRole('button', { name: 'Crear promoción' }));
    escribir('Nombre', ' Verano ');
    escribir('Porcentaje', '25');
    escribir('Cuántos meses', '1');
    escribir('Para qué plan', 'a');
    expect(dialogo().getByText('25 % menos el primer mes. En el plan Uno, US$ 15.00 en vez de US$ 20.00.')).toBeInTheDocument();
    fireEvent.click(dialogo().getByRole('button', { name: 'Crear promoción' }));
    await waitFor(() => expect(mocks.crearPromocion).toHaveBeenCalledWith({
      nombre: 'Verano', tipo: 'PORCENTAJE', valor: 25, moneda: null, meses: 1, planId: 'a', empiezaEl: null, terminaEl: null, publica: false, activa: true,
    }));
    expect(await screen.findByText('Promoción creada: Verano.')).toHaveFocus();
  });

  it('avisa si el monto está en otra moneda o si anunciada no se vería', async () => {
    await abrir([]);
    fireEvent.click(screen.getByRole('button', { name: 'Crear promoción' }));
    escribir('Descuenta', 'MONTO');
    escribir('Para qué plan', 'b');
    expect(dialogo().getByText(/se cobra en otra moneda/)).toBeInTheDocument();
    fireEvent.click(dialogo().getByRole('checkbox', { name: /^Anunciarla/ }));
    expect(dialogo().getByText(/no se verá en la página principal/)).toBeInTheDocument();
  });

  it('al eliminar dice que quien la tiene la conserva', async () => {
    await abrir();
    mocks.eliminarPromocion.mockResolvedValue(null);
    fireEvent.click(screen.getByRole('button', { name: 'Eliminar Apertura' }));
    expect(screen.getByRole('dialog')).toHaveTextContent('1 cliente que ya la tiene conserva su descuento.');
    fireEvent.click(dialogo().getByRole('button', { name: 'Sí, eliminar' }));
    await waitFor(() => expect(mocks.eliminarPromocion).toHaveBeenCalledWith('x'));
  });
});
