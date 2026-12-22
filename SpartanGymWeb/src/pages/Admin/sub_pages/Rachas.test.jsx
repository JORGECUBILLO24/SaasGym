import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Rachas from './Rachas';

const mocks = vi.hoisted(() => ({ recompensas: vi.fn(), crear: vi.fn(), actualizar: vi.fn(), eliminar: vi.fn() }));
vi.mock('../../../services/api', () => ({ rachasApi: mocks }));

const montar = () => render(<MemoryRouter><Rachas /></MemoryRouter>);

describe('recompensas por racha', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.recompensas.mockResolvedValue([
      { id: 'r1', dias: 15, titulo: 'Batido gratis', tipo: 'PREMIO', activa: true },
      { id: 'r2', dias: 30, titulo: 'Diez por ciento', tipo: 'DESCUENTO', porcentaje: 10, activa: false },
    ]);
    mocks.actualizar.mockResolvedValue({});
    mocks.crear.mockResolvedValue({});
  });

  it('se filtran por estado', async () => {
    montar();
    await screen.findByText('Batido gratis');
    fireEvent.click(screen.getByRole('button', { name: 'Inactivas' }));
    expect(screen.queryByText('Batido gratis')).not.toBeInTheDocument();
    expect(screen.getByText('Diez por ciento')).toBeInTheDocument();
  });

  it('editar carga los datos, y una nueva después empieza limpia', async () => {
    montar();
    fireEvent.click(await screen.findByRole('button', { name: 'Editar recompensa de 15 días' }));
    fireEvent.change(screen.getByLabelText('Días de racha'), { target: { value: '20' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }));
    await waitFor(() => expect(mocks.actualizar).toHaveBeenCalledWith('r1', {
      dias: 20, titulo: 'Batido gratis', descripcion: null, tipo: 'PREMIO', porcentaje: null, activa: true,
    }));
    fireEvent.click(await screen.findByRole('button', { name: 'Nueva recompensa' }));
    expect(screen.getByLabelText('Título que verá el socio')).toHaveValue('');
  });

  it('fuera de rango o sin título no guarda', async () => {
    montar();
    await screen.findByText('Batido gratis');
    fireEvent.click(screen.getByRole('button', { name: 'Nueva recompensa' }));
    fireEvent.change(screen.getByLabelText('Días de racha'), { target: { value: '400' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar recompensa' }));
    expect(screen.getByText('Los días de racha van de 1 a 365.')).toBeInTheDocument();
    expect(screen.getByLabelText('Título que verá el socio')).toHaveAttribute('aria-invalid', 'true');
    expect(mocks.crear).not.toHaveBeenCalled();
  });
});
