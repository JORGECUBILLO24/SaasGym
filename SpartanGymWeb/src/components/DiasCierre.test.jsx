import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import DiasCierre from './DiasCierre';

const mocks = vi.hoisted(() => ({
  diasCierre: vi.fn(),
  agregarDiaCierre: vi.fn(),
  quitarDiaCierre: vi.fn(),
}));

vi.mock('../services/api', () => ({ rachasApi: mocks }));

describe('días cerrados del gimnasio', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.diasCierre.mockResolvedValue([{ id: 'd1', fecha: '2026-12-25', motivo: 'Navidad' }]);
    mocks.agregarDiaCierre.mockResolvedValue({ id: 'd2', fecha: '2027-01-01' });
    mocks.quitarDiaCierre.mockResolvedValue(null);
  });

  it('marca un día con el cuadro de fecha y lo envía tal cual', async () => {
    render(<DiasCierre />);
    const seccion = await screen.findByRole('region', { name: 'Días cerrados' });
    expect(await within(seccion).findByText('Navidad')).toBeInTheDocument();

    const campo = within(seccion).getByLabelText('Fecha');
    expect(campo).toHaveAttribute('type', 'date');
    fireEvent.change(campo, { target: { value: '2027-01-01' } });
    fireEvent.change(within(seccion).getByLabelText('Motivo (opcional)'), { target: { value: ' Año nuevo ' } });
    fireEvent.click(within(seccion).getByRole('button', { name: /Marcar cerrado/ }));

    await waitFor(() => expect(mocks.agregarDiaCierre).toHaveBeenCalledWith({ fecha: '2027-01-01', motivo: 'Año nuevo' }));
    expect(await within(seccion).findByRole('status')).toHaveTextContent('quedó como día cerrado');
  });

  it('quita un día cerrado', async () => {
    render(<DiasCierre />);
    fireEvent.click(await screen.findByRole('button', { name: /Quitar el cierre del/ }));
    await waitFor(() => expect(mocks.quitarDiaCierre).toHaveBeenCalledWith('d1'));
  });
});
