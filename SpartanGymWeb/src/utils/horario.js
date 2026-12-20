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

// ─── Calendario y reloj (selector de fecha y hora) ─────────────────────────

/** Cabecera de la semana del calendario, de domingo a sábado, como en la captura de Jorge. */
export const SEMANA_CALENDARIO = [
  { corto: 'D', largo: 'Domingo' },
  { corto: 'L', largo: 'Lunes' },
  { corto: 'MX', largo: 'Martes' },
  { corto: 'M', largo: 'Miércoles' },
  { corto: 'J', largo: 'Jueves' },
  { corto: 'V', largo: 'Viernes' },
  { corto: 'S', largo: 'Sábado' },
];
export const MESES_CORTOS = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic'];
export const MESES_LARGOS = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];
const DIAS_CABECERA = ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb'];

/** «2026-09-29» → Date local (sin correrla por la zona horaria). */
export const fechaDesdeIso = (iso) => {
  const [anio, mes, dia] = String(iso ?? '').slice(0, 10).split('-').map(Number);
  return anio && mes && dia ? new Date(anio, mes - 1, dia) : null;
};

/** Date → «2026-09-29». */
export const isoDesdeFecha = (fecha) => [
  fecha.getFullYear(),
  String(fecha.getMonth() + 1).padStart(2, '0'),
  String(fecha.getDate()).padStart(2, '0'),
].join('-');

/** «2026-09-29» → «Mar, Sep 29», como la cabecera del selector. */
export const cabeceraFecha = (iso) => {
  const f = fechaDesdeIso(iso);
  return f ? `${DIAS_CABECERA[f.getDay()]}, ${MESES_CORTOS[f.getMonth()]} ${f.getDate()}` : '—';
};

/** «2026-09-29» → «29 de septiembre de 2026». */
export const fechaLarga = (iso) => {
  const f = fechaDesdeIso(iso);
  return f ? `${f.getDate()} de ${MESES_LARGOS[f.getMonth()]} de ${f.getFullYear()}` : '—';
};

/** Las 6 semanas (42 días, de domingo a sábado) que muestra el calendario de un mes. */
export const semanasDelMes = (anio, mes) => {
  const primero = new Date(anio, mes, 1);
  const inicio = new Date(anio, mes, 1 - primero.getDay());
  return Array.from({ length: 42 }, (_, i) => new Date(inicio.getFullYear(), inicio.getMonth(), inicio.getDate() + i));
};

/** ¿El horario general abre ese día? (rige ese mes y ese día de la semana está elegido). */
export const abreSegunGeneral = (general, iso) => {
  const f = fechaDesdeIso(iso);
  if (!general || !f) return false;
  const codigo = DIAS_SEMANA[(f.getDay() + 6) % 7].codigo; // getDay: 0 = domingo; LU es el primero
  return general.meses.includes(String(iso).slice(0, 7)) && general.diasSemana.includes(codigo);
};

/** «21:05» → «09:05 PM». Sin dato, cadena vacía. */
export const a12 = (hhmm) => {
  const m = /^(\d{1,2}):(\d{2})/.exec(String(hhmm ?? ''));
  if (!m) return '';
  const h = Number(m[1]);
  return `${String(h % 12 === 0 ? 12 : h % 12).padStart(2, '0')}:${m[2]} ${h < 12 ? 'AM' : 'PM'}`;
};

/** «09:05 PM» → «21:05». Si ya viene en 24 h, la deja igual. */
export const a24 = (texto) => {
  const valor = String(texto ?? '').trim();
  if (/^\d{1,2}:\d{2}$/.test(valor)) return valor.padStart(5, '0');
  const { hora, minuto, periodo } = partesHora(valor);
  const h = (hora % 12) + (periodo === 'PM' ? 12 : 0);
  return `${String(h).padStart(2, '0')}:${minuto}`;
};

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
