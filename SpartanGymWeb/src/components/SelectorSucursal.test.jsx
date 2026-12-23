import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SucursalProvider } from '../context/SucursalContext';
import SelectorSucursal from './SelectorSucursal';

const mocks = vi.hoisted(() => ({ listar: vi.fn() }));
vi.mock('../services/api', () => ({ sucursalesApi: { listar: mocks.listar } }));

const abrir = () => render(<SucursalProvider><SelectorSucursal /></SucursalProvider>);
const selector = () => screen.findByLabelText('Sucursal que se muestra');

describe('sucursal que filtra el inicio y los reportes', () => {
  beforeEach(() => {
    window.localStorage.clear();
    mocks.listar.mockReset().mockResolvedValue([{ id: 'suc-1', nombre: 'Centro' }, { id: 'suc-2', nombre: 'Norte' }]);
  });

  it('elige una sucursal y permite volver a todas', async () => {
    abrir();
    expect(await selector()).toHaveValue('');

    fireEvent.change(await selector(), { target: { value: 'suc-2' } });
    expect(window.localStorage.getItem('global_sucursal_id')).toBe('suc-2');

    fireEvent.change(await selector(), { target: { value: '' } });
    expect(window.localStorage.getItem('global_sucursal_id')).toBeNull();
  });

  it('avisa si la sucursal guardada ya no está en la lista, en vez de mostrar «Todas»', async () => {
    window.localStorage.setItem('global_sucursal_id', 'suc-vieja');
    abrir();

    expect(await screen.findByRole('option', { name: /ya no está/i })).toBeInTheDocument();
    expect(await selector()).toHaveValue('suc-vieja');
  });

  it('si no se pueden cargar deja volver a todas', async () => {
    window.localStorage.setItem('global_sucursal_id', 'suc-1');
    mocks.listar.mockRejectedValue(new Error('sin red'));
    abrir();

    expect(within(await selector()).getByRole('option', { name: 'La sucursal elegida antes' })).toBeInTheDocument();
    fireEvent.change(await selector(), { target: { value: '' } });
    expect(window.localStorage.getItem('global_sucursal_id')).toBeNull();
  });

  it('con una sola sucursal no aparece', async () => {
    mocks.listar.mockResolvedValue([{ id: 'suc-1', nombre: 'Centro' }]);
    abrir();
    await waitFor(() => expect(mocks.listar).toHaveBeenCalled());
    expect(screen.queryByLabelText('Sucursal que se muestra')).not.toBeInTheDocument();
  });
});
