import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  consultar: vi.fn(),
  guardarGeneral: vi.fn(),
  guardarDia: vi.fn(),
  quitarDia: vi.fn(),
}));

vi.mock('../../../services/api', () => ({ horarioApi: mocks }));

const GENERAL = { diasSemana: ['LU', 'MA', 'MI', 'JU', 'VI', 'SA'], apertura: '06:00', cierre: '21:00', meses: ['2026-12'] };

/** Diciembre de 2026 con el horario de lunes a sábado; el 25 cerrado por Navidad. */
const respuesta = (desde, hasta) => {
  const dias = [];
  for (let d = new Date(`${desde}T12:00:00`); d <= new Date(`${hasta}T12:00:00`); d.setDate(d.getDate() + 1)) {
    const fecha = d.toISOString().slice(0, 10);
    const enDiciembre = fecha.startsWith('2026-12');
    if (fecha === '2026-12-25') dias.push({ fecha, estado: 'CERRADO', nota: 'Navidad', especial: true });
    else if (!enDiciembre) dias.push({ fecha, estado: 'SIN_HORARIO', especial: false });
    else if (d.getDay() === 0) dias.push({ fecha, estado: 'CERRADO', especial: false });
    else dias.push({ fecha, estado: 'ABIERTO', apertura: '06:00', cierre: '21:00', especial: false });
  }
  return { general: GENERAL, dias };
};

let Horario;

describe('horario del gimnasio', () => {
  beforeEach(async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 15, 10, 0));
    vi.clearAllMocks();
    mocks.consultar.mockImplementation((desde, hasta) => Promise.resolve(respuesta(desde, hasta)));
    mocks.guardarGeneral.mockResolvedValue(GENERAL);
    mocks.guardarDia.mockResolvedValue({});
    mocks.quitarDia.mockResolvedValue({});
    vi.resetModules();
    Horario = (await import('./Horario')).default;
  });

  afterEach(() => vi.useRealTimers());

  it('muestra el horario guardado y el calendario del mes', async () => {
    render(<Horario />);
    expect(await screen.findByText(/Lu a Sa, 06:00 AM a 09:00 PM/)).toBeInTheDocument();
    expect(mocks.consultar).toHaveBeenCalledWith('2026-11-29', '2027-01-09');
    expect(screen.getByRole('button', { name: /25 de diciembre de 2026: cerrado. Nota: Navidad/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /21 de diciembre de 2026: abierto de 06:00 AM a 09:00 PM/ })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar horario general' }));
    expect(screen.getByLabelText('Hora de apertura')).toHaveTextContent('06:00 AM');
  });

  it('el horario general se aplica en los meses que se eligen', async () => {
    render(<Horario />);
    await screen.findByText(/Lu a Sa/);
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar horario general' }));
    fireEvent.click(screen.getByRole('button', { name: 'Domingo' }));   // ahora también abre domingo
    fireEvent.click(screen.getByRole('button', { name: 'Año siguiente' }));
    fireEvent.click(screen.getByRole('button', { name: 'Todos los meses de 2027' }));
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar horario' }));

    await waitFor(() => expect(mocks.guardarGeneral).toHaveBeenCalledOnce());
    const enviado = mocks.guardarGeneral.mock.calls[0][0];
    expect(enviado.diasSemana).toEqual(['LU', 'MA', 'MI', 'JU', 'VI', 'SA', 'DO']);
    expect(enviado.apertura).toBe('06:00');
    expect(enviado.meses).toHaveLength(13);   // diciembre de 2026 y todo 2027
    expect(enviado.meses[0]).toBe('2026-12');
    expect(await screen.findByText(/Horario aplicado en 13 meses/)).toBeInTheDocument();
  });

  it('sin meses no guarda y lo dice', async () => {
    render(<Horario />);
    await screen.findByText(/Lu a Sa/);
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar horario general' }));
    fireEvent.click(screen.getByRole('button', { name: 'diciembre de 2026' }));
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar horario' }));
    expect(screen.getByText('Elige al menos un mes.')).toBeInTheDocument();
    expect(mocks.guardarGeneral).not.toHaveBeenCalled();
  });

  it('un día se marca cerrado con una nota', async () => {
    render(<Horario />);
    fireEvent.click(await screen.findByRole('button', { name: /24 de diciembre de 2026: abierto/ }));
    const dialogo = screen.getByRole('dialog', { name: '24 de diciembre de 2026' });
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Cerrado' }));
    fireEvent.change(within(dialogo).getByRole('textbox'), { target: { value: 'Nochebuena' } });
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    await waitFor(() => expect(mocks.guardarDia).toHaveBeenCalledWith('2026-12-24', {
      cerrado: true, apertura: null, cierre: null, nota: 'Nochebuena',
    }));
  });

  it('abrir un domingo que el horario no abre pide horario especial', async () => {
    render(<Horario />);
    fireEvent.click(await screen.findByRole('button', { name: /20 de diciembre de 2026: cerrado/ }));
    const dialogo = screen.getByRole('dialog', { name: '20 de diciembre de 2026' });
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Abierto' }));
    expect(within(dialogo).getByRole('checkbox')).toBeChecked();
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    await waitFor(() => expect(mocks.guardarDia).toHaveBeenCalledWith('2026-12-20', {
      cerrado: false, apertura: '06:00', cierre: '21:00', nota: null,
    }));
  });

  it('el mes abre el calendario para ir a cualquier fecha y editar ese día', async () => {
    render(<Horario />);
    fireEvent.click(await screen.findByRole('button', { name: /diciembre de 2026: elegir fecha en el calendario/ }));
    const selector = screen.getByRole('dialog', { name: 'Ir a una fecha del calendario' });
    fireEvent.click(within(selector).getByRole('button', { name: 'Mes siguiente' }));
    fireEvent.click(within(selector).getByRole('button', { name: '6 de enero de 2027' }));
    fireEvent.click(within(selector).getByRole('button', { name: 'Ok' }));

    // Salta a enero de 2027 y abre el 6 para editarlo.
    await waitFor(() => expect(mocks.consultar).toHaveBeenLastCalledWith('2026-12-27', '2027-02-06'));
    expect(await screen.findByRole('dialog', { name: '6 de enero de 2027' })).toBeInTheDocument();
  });

  it('un día especial vuelve al horario general', async () => {
    render(<Horario />);
    fireEvent.click(await screen.findByRole('button', { name: /25 de diciembre de 2026/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Volver al horario general' }));
    await waitFor(() => expect(mocks.quitarDia).toHaveBeenCalledWith('2026-12-25'));
  });
});
