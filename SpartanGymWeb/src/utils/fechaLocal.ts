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
