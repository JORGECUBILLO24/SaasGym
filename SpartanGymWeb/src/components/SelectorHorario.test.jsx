import { useState } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { SelectorDias, SelectorHora } from './SelectorHorario';
import { diasDesdeApi, partesHora, textoDias, unirHora } from '../utils/horario';

const ConHora = ({ inicial }) => {
  const [hora, setHora] = useState(inicial);
  return (<><SelectorHora id="h" etiqueta="Apertura" value={hora} onChange={setHora} /><output>{hora}</output></>);
};

const ConDias = ({ inicial }) => {
  const [dias, setDias] = useState(inicial);
  return (<><SelectorDias value={dias} onChange={setDias} /><output>{dias.join(',')}</output></>);
};

describe('selector de hora', () => {
  it('arma la hora eligiendo hora, minutos y AM/PM', () => {
    render(<ConHora inicial="06:00 AM" />);
    fireEvent.change(screen.getByLabelText('Apertura: hora'), { target: { value: '7' } });
    fireEvent.change(screen.getByLabelText('Apertura: minutos'), { target: { value: '45' } });
    fireEvent.click(screen.getByRole('button', { name: 'PM' }));
    expect(screen.getByRole('status')).toHaveTextContent('07:45 PM');
    expect(screen.getByRole('button', { name: 'PM' })).toHaveAttribute('aria-pressed', 'true');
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

  it('tiene atajos para lunes a viernes y toda la semana', () => {
    render(<ConDias inicial={[]} />);
    fireEvent.click(screen.getByRole('button', { name: 'Lun a vie' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MA,MI,JU,VI');
    fireEvent.click(screen.getByRole('button', { name: 'Todos' }));
    expect(screen.getByRole('status')).toHaveTextContent('LU,MA,MI,JU,VI,SA,DO');
  });
});

describe('utilidades de horario', () => {
  it('lee y arma horas de 12 horas', () => {
    expect(partesHora('6:30 pm')).toEqual({ hora: 6, minuto: '30', periodo: 'PM' });
    expect(partesHora('basura')).toEqual({ hora: 6, minuto: '00', periodo: 'AM' });
    expect(unirHora({ hora: 9, minuto: '05', periodo: 'AM' })).toBe('09:05 AM');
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
