// La API manda las fechas en UTC. Se muestran en la hora de los gimnasios, no en la del equipo.
const ZONA = 'America/Managua';

const formatear = (fecha: string | null | undefined, opciones: Intl.DateTimeFormatOptions): string => {
  const valor = fecha ? new Date(fecha) : null;
  if (!valor || Number.isNaN(valor.getTime())) return '';
  return new Intl.DateTimeFormat('es-NI', { timeZone: ZONA, ...opciones }).format(valor);
};

/** «10 jul 2026» */
export const fechaCorta = (fecha: string | null | undefined): string =>
  formatear(fecha, { day: 'numeric', month: 'short', year: 'numeric' });

/** «20 dic 2026, 8:15 p. m.» */
export const fechaYHora = (fecha: string | null | undefined): string =>
  formatear(fecha, { day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit' });

/** «15 mar 2027», para fechas sin hora («2027-03-15»): son ese día en cualquier zona. */
export const fechaDia = (fecha: string | null | undefined): string =>
  /^\d{4}-\d{2}-\d{2}$/.test(fecha || '')
    ? formatear(`${fecha}T00:00:00Z`, { timeZone: 'UTC', day: 'numeric', month: 'short', year: 'numeric' })
    : '';

/** El día de hoy de los gimnasios, como «2027-03-15». */
export const hoyLocal = (ahora: Date = new Date()): string =>
  new Intl.DateTimeFormat('en-CA', { timeZone: ZONA, year: 'numeric', month: '2-digit', day: '2-digit' }).format(ahora);

/** Días del calendario entre una fecha con hora y hoy, en la zona de los gimnasios. */
export const diasDesde = (fecha: string, ahora: Date = new Date()): number =>
  Math.round((Date.parse(hoyLocal(ahora)) - Date.parse(hoyLocal(new Date(fecha)))) / 86_400_000);

const relativo = new Intl.RelativeTimeFormat('es', { numeric: 'always' });

/** «hace 3 horas», «ayer», «hace 2 meses» */
export const haceCuanto = (fecha: string | null | undefined, ahora: Date = new Date()): string => {
  if (!fecha || Number.isNaN(Date.parse(fecha))) return '';
  const dias = diasDesde(fecha, ahora);
  if (dias >= 365) return relativo.format(-Math.floor(dias / 365), 'year');
  if (dias >= 30) return relativo.format(-Math.floor(dias / 30), 'month');
  if (dias >= 1) return dias === 1 ? 'ayer' : relativo.format(-dias, 'day');
  const minutos = Math.floor((ahora.getTime() - Date.parse(fecha)) / 60_000);
  if (minutos < 1) return 'hace un momento';
  return minutos < 60 ? relativo.format(-minutos, 'minute') : relativo.format(-Math.floor(minutos / 60), 'hour');
};
