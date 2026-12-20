// Horario de una sucursal: horas «06:00 AM» y días de la semana LU..DO, igual que los guarda la API.

export const DIAS_SEMANA = [
  { codigo: 'LU', corto: 'Lu', largo: 'Lunes' },
  { codigo: 'MA', corto: 'Ma', largo: 'Martes' },
  { codigo: 'MI', corto: 'Mi', largo: 'Miércoles' },
  { codigo: 'JU', corto: 'Ju', largo: 'Jueves' },
  { codigo: 'VI', corto: 'Vi', largo: 'Viernes' },
  { codigo: 'SA', corto: 'Sa', largo: 'Sábado' },
  { codigo: 'DO', corto: 'Do', largo: 'Domingo' },
];

export const TODOS_LOS_DIAS = DIAS_SEMANA.map((d) => d.codigo);
export const LUNES_A_VIERNES = TODOS_LOS_DIAS.slice(0, 5);

/** «06:30 PM» → { hora: 6, minuto: '30', periodo: 'PM' }. Lo que no se entienda cae en 06:00 AM. */
export const partesHora = (valor) => {
  const m = /^(\d{1,2}):(\d{2})\s*(AM|PM)$/i.exec(String(valor ?? '').trim());
  if (!m) return { hora: 6, minuto: '00', periodo: 'AM' };
  const hora = Math.min(12, Math.max(1, Number(m[1])));
  return { hora, minuto: m[2], periodo: m[3].toUpperCase() };
};

/** { hora: 6, minuto: '30', periodo: 'PM' } → «06:30 PM». */
export const unirHora = ({ hora, minuto, periodo }) => `${String(hora).padStart(2, '0')}:${minuto} ${periodo}`;

/** Días elegidos en el orden de la semana y sin repetir. */
export const ordenarDias = (dias) => TODOS_LOS_DIAS.filter((codigo) => (dias ?? []).includes(codigo));

/** La API guarda «LU,MA,MI»; sin dato se entiende toda la semana. */
export const diasDesdeApi = (texto) => (texto ? ordenarDias(String(texto).split(',')) : [...TODOS_LOS_DIAS]);

/** Texto corto para tarjetas: «Todos los días», «Lunes a viernes», «Lu a Sa» o «Lu, Mi, Vi». */
export const textoDias = (dias) => {
  const elegidos = ordenarDias(dias);
  if (!elegidos.length) return 'Sin días';
  if (elegidos.length === 7) return 'Todos los días';
  if (elegidos.join() === LUNES_A_VIERNES.join()) return 'Lunes a viernes';
  const indices = elegidos.map((d) => TODOS_LOS_DIAS.indexOf(d));
  const seguidos = indices.every((i, n) => n === 0 || i === indices[n - 1] + 1);
  const corto = (codigo) => DIAS_SEMANA.find((d) => d.codigo === codigo).corto;
  if (seguidos && elegidos.length > 2) return `${corto(elegidos[0])} a ${corto(elegidos[elegidos.length - 1])}`;
  return elegidos.map(corto).join(', ');
};
