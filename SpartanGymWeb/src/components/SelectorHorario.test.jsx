import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { SelectorDias } from './SelectorHorario';
import { CampoFecha, CampoHora, DialogoFechaHora } from './SelectorFechaHora';
import {
  a12, a24, abreSegunGeneral, cabeceraFecha, diasDesdeApi, partesHora, semanasDelMes, textoDias, unirHora,
} from '../utils/horario';

const ConDias = ({ inicial }) => {
  const [dias, setDias] = useState(inicial);
  return (<><SelectorDias value={dias} onChange={setDias} /><output>{dias.join(',')}</output></>);
};

const ConHora = ({ inicial, formato12 }) => {
  const [hora, setHora] = useState(inicial);
  return (<><CampoHora id="h" etiqueta="Apertura" value={hora} onChange={setHora} formato12={formato12} /><output>{hora}</output></>);
};

const ConFecha = ({ inicial }) => {
  const [fecha, setFecha] = useState(inicial);
  return (<><CampoFecha id="f" etiqueta="Inicio" value={fecha} onChange={setFecha} /><output>{fecha}</output></>);
};

describe('selector de fecha y hora (Material)', () => {
  it('la cabecera muestra la fecha y la hora, y el calendario la semana D L MX M J V S', () => {
    render(<DialogoFechaHora modo="fechaHora" fecha="2024-09-29" hora="21:20" onAceptar={() => {}} onCancelar={() => {}} />);
    const dialogo = screen.getByRole('dialog');
    expect(dialogo).toHaveTextContent('Dom, Sep 29');
    expect(dialogo).toHaveTextContent('09:20 PM');
    expect(dialogo).toHaveTextContent('Septiembre de 2024');
    expect(dialogo).toHaveTextContent('DLMXMJVS');
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Ok' })).toBeInTheDocument();
  });

  it('elige el día con las flechas del mes y pasa al reloj', () => {
    const onAceptar = vi.fn();
    render(<DialogoFechaHora modo="fechaHora" fecha="2024-09-29" hora="21:20" onAceptar={onAceptar} onCancelar={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'Mes siguiente' }));
    fireEvent.click(screen.getByRole('button', { name: '3 de octubre de 2024' }));
    // Ya en el reloj: 7 en punto, 45 minutos, AM.
    fireEvent.click(screen.getByRole('button', { name: '7 en punto' }));
    fireEvent.click(screen.getByRole('button', { name: '45 minutos' }));
    fireEvent.click(within(screen.getByRole('group', { name: 'AM o PM' })).getByRole('button', { name: 'AM' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));
    expect(onAceptar).toHaveBeenCalledWith({ fecha: '2024-10-03', hora: '07:45' });
  });

  it('al tocar el mes salen los meses del año, y al elegir uno salen sus días', () => {
    const onAceptar = vi.fn();
    render(<DialogoFechaHora modo="fecha" fecha="2026-12-20" onAceptar={onAceptar} onCancelar={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'diciembre de 2026: elegir otro mes' }));

    const meses = screen.getByRole('group', { name: 'Meses de 2026' });
    expect(within(meses).getAllByRole('button')).toHaveLength(12);
    expect(within(meses).getByRole('button', { name: 'diciembre de 2026' })).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(screen.getByRole('button', { name: 'Año siguiente' }));
    fireEvent.click(within(screen.getByRole('group', { name: 'Meses de 2027' })).getByRole('button', { name: 'marzo de 2027' }));

    // De vuelta en los días, ya en marzo de 2027.
    expect(screen.getByRole('dialog')).toHaveTextContent('Marzo de 2027');
    fireEvent.click(screen.getByRole('button', { name: '15 de marzo de 2027' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));
    expect(onAceptar).toHaveBeenCalledWith({ fecha: '2027-03-15', hora: undefined });
  });

  it('los meses sin días dentro del rango no se pueden elegir', () => {
    render(<DialogoFechaHora modo="fecha" fecha="2026-12-20" min="2026-12-10" onAceptar={() => {}} onCancelar={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'diciembre de 2026: elegir otro mes' }));
    expect(screen.getByRole('button', { name: 'noviembre de 2026' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'diciembre de 2026' })).toBeEnabled();
  });

  it('Cancelar y Escape cierran sin cambiar nada', () => {
    const onCancelar = vi.fn();
    const onAceptar = vi.fn();
    render(<DialogoFechaHora modo="fecha" fecha="2024-09-29" onAceptar={onAceptar} onCancelar={onCancelar} />);
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onCancelar).toHaveBeenCalledTimes(2);
    expect(onAceptar).not.toHaveBeenCalled();
  });

  it('no deja elegir días fuera del rango', () => {
    render(<DialogoFechaHora modo="fecha" fecha="2024-09-15" min="2024-09-10" onAceptar={() => {}} onCancelar={() => {}} />);
    expect(screen.getByRole('button', { name: '9 de septiembre de 2024' })).toBeDisabled();
    expect(screen.getByRole('button', { name: '10 de septiembre de 2024' })).toBeEnabled();
  });

  it('el campo de hora abre el reloj y guarda en 24 h o en AM/PM', () => {
    const { unmount } = render(<ConHora inicial="06:00" />);
    fireEvent.click(screen.getByLabelText('Apertura'));
    fireEvent.click(screen.getByRole('button', { name: '9 en punto' }));
    fireEvent.click(screen.getByRole('button', { name: 'PM' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));
    expect(screen.getByRole('status')).toHaveTextContent('21:00');
    expect(screen.getByLabelText('Apertura')).toHaveTextContent('09:00 PM');
    unmount();

    render(<ConHora inicial="06:00 AM" formato12 />);
    fireEvent.click(screen.getByLabelText('Apertura'));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));
    expect(screen.getByRole('status')).toHaveTextContent('06:00 AM');
  });

  it('el campo de fecha abre el calendario', () => {
    render(<ConFecha inicial="2024-09-29" />);
    expect(screen.getByLabelText('Inicio')).toHaveTextContent('29 de septiembre de 2024');
    fireEvent.click(screen.getByLabelText('Inicio'));
    fireEvent.click(screen.getByRole('button', { name: '1 de septiembre de 2024' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));
    expect(screen.getByRole('status')).toHaveTextContent('2024-09-01');
  });
});

describe('selector de días', () => {
  it('marca y desmarca días, y los deja en orden de la semana', () => {
    render(<ConDias inicial={['SA']} />);
    fireEvent.click(screen.getByRole('button', { name: 'Lunes' }));
    fireEvent.click(screen.getByRole('button', { name: 'Miércoles' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MI,SA');
    fireEvent.click(screen.getByRole('button', { name: 'Sábado' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MI');
    expect(screen.getByRole('button', { name: 'Lunes' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('tiene atajos para lunes a viernes, lunes a sábado y toda la semana', () => {
    render(<ConDias inicial={[]} />);
    fireEvent.click(screen.getByRole('button', { name: 'Lun a vie' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MA,MI,JU,VI');
    fireEvent.click(screen.getByRole('button', { name: 'Lun a sáb' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MA,MI,JU,VI,SA');
    fireEvent.click(screen.getByRole('button', { name: 'Todos' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MA,MI,JU,VI,SA,DO');
  });
});

describe('utilidades de horario', () => {
  it('lee y arma horas de 12 y 24 horas', () => {
    expect(partesHora('6:30 pm')).toEqual({ hora: 6, minuto: '30', periodo: 'PM' });
    expect(partesHora('basura')).toEqual({ hora: 6, minuto: '00', periodo: 'AM' });
    expect(unirHora({ hora: 9, minuto: '05', periodo: 'AM' })).toBe('09:05 AM');
    expect(a12('21:05')).toBe('09:05 PM');
    expect(a12('00:30')).toBe('12:30 AM');
    expect(a12('12:00')).toBe('12:00 PM');
    expect(a24('09:05 PM')).toBe('21:05');
    expect(a24('12:30 AM')).toBe('00:30');
    expect(a24('7:15')).toBe('07:15');
  });

  it('arma el calendario y la cabecera', () => {
    const semanas = semanasDelMes(2024, 8); // septiembre de 2024 empieza en domingo
    expect(semanas).toHaveLength(42);
    expect(semanas[0].getDate()).toBe(1);
    expect(cabeceraFecha('2024-09-29')).toBe('Dom, Sep 29');
  });

  it('sabe si el horario general abre un día', () => {
    const general = { diasSemana: ['LU', 'MA', 'MI', 'JU', 'VI', 'SA'], apertura: '06:00', cierre: '21:00', meses: ['2026-12'] };
    expect(abreSegunGeneral(general, '2026-12-21')).toBe(true);   // lunes
    expect(abreSegunGeneral(general, '2026-12-20')).toBe(false);  // domingo
    expect(abreSegunGeneral(general, '2027-01-04')).toBe(false);  // mes sin horario
    expect(abreSegunGeneral(null, '2026-12-21')).toBe(false);
  });

  it('resume los días para las tarjetas', () => {
    expect(textoDias(diasDesdeApi(null))).toBe('Todos los días');
    expect(textoDias(['VI', 'LU', 'MA', 'MI', 'JU'])).toBe('Lunes a viernes');
    expect(textoDias(['LU', 'MA', 'MI', 'JU', 'VI', 'SA'])).toBe('Lu a Sa');
    expect(textoDias(['LU', 'MI', 'VI'])).toBe('Lu, Mi, Vi');
    expect(textoDias([])).toBe('Sin días');
    expect(diasDesdeApi('SA,LU')).toEqual(['LU', 'SA']);
  });
});

describe('error en los selectores', () => {
  it('sin ningún día, el grupo de días queda marcado con error', () => {
    const { rerender } = render(<SelectorDias value={['LU']} onChange={() => {}} error="" />);
    expect(screen.getByRole('group', { name: 'Días que abre' })).not.toHaveAttribute('aria-invalid', 'true');
    rerender(<SelectorDias value={[]} onChange={() => {}} error="Elige al menos un día." />);
    expect(screen.getByRole('group', { name: 'Días que abre' })).toHaveAttribute('aria-invalid', 'true');
  });

  it('la hora marca el error en el control que se ve como campo', () => {
    render(<CampoHora id="h" etiqueta="Cierre" value="05:00" onChange={() => {}} conError />);
    expect(screen.getByLabelText('Cierre')).toHaveAttribute('aria-invalid', 'true');
  });
});
