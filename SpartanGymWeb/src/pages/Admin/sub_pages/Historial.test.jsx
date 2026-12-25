import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Historial from './Historial';

const mocks = vi.hoisted(() => ({ buscar: vi.fn() }));
vi.mock('../../../services/api', () => ({ historialApi: mocks }));

const registro = (id, resto) => ({
  id, fecha: '2026-12-20T15:00:00Z', quien: 'admin@ejemplo.test', rol: 'ROLE_ADMIN', accion: 'Cambió un plan', sobre: 'Mensual', cambios: [], ...resto,
});

describe('historial', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.buscar.mockResolvedValue({ registros: [registro(9, { cambios: [{ campo: 'Precio', antes: '900', despues: '950' }] })], hayMas: false });
  });

  it('dice quién, qué, y el antes y el después', async () => {
    render(<Historial />);
    expect(await screen.findByText('Cambió un plan')).toBeInTheDocument();
    expect(screen.getByText('Mensual')).toBeInTheDocument();
    expect(screen.getByText('admin@ejemplo.test')).toBeInTheDocument();
    expect(screen.getByText('900').tagName).toBe('DEL');
    expect(screen.getByText('950').tagName).toBe('INS');
  });

  it('las claves de la configuración salen con su nombre', async () => {
    mocks.buscar.mockResolvedValue({ registros: [registro(1, { cambios: [{ campo: 'taxRate', antes: '15', despues: null }] })], hayMas: false });
    render(<Historial />);
    expect(await screen.findByText('Impuesto (%):')).toBeInTheDocument();
    expect(screen.getByText('vacío')).toBeInTheDocument();
  });

  it('trae más desde el último que se ve, sin quitar los de antes', async () => {
    mocks.buscar.mockResolvedValueOnce({ registros: [registro(9), registro(8, { accion: 'Cobró una membresía' })], hayMas: true });
    render(<Historial />);
    mocks.buscar.mockResolvedValueOnce({ registros: [registro(3, { accion: 'Cerró la caja' })], hayMas: false });
    fireEvent.click(await screen.findByRole('button', { name: 'Ver más antiguos' }));
    expect(await screen.findByText('Cerró la caja')).toBeInTheDocument();
    expect(screen.getByText('Cobró una membresía')).toBeInTheDocument();
    expect(mocks.buscar).toHaveBeenLastCalledWith(expect.objectContaining({ antesDe: 8 }));
    expect(screen.queryByRole('button', { name: 'Ver más antiguos' })).not.toBeInTheDocument();
  });

  it('una búsqueda sin resultados no parece un historial vacío', async () => {
    render(<Historial />);
    await screen.findByText('Cambió un plan');
    mocks.buscar.mockResolvedValue({ registros: [], hayMas: false });
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'nada' } });
    expect(await screen.findByText('Sin resultados')).toBeInTheDocument();
    await waitFor(() => expect(mocks.buscar).toHaveBeenLastCalledWith({ texto: 'nada', desde: '', hasta: '' }));
  });
});
