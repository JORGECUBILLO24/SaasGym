import { diasDesde } from './fechaLocal';
import { plural } from './textos';

const DIAS_SIN_ACTIVIDAD = 14;
const SIN_COBRO = { estado: 'SIN_COBRO', enPrueba: false, proximoCobro: null, diasRestantes: null, total: 0, monedaCobro: 'NIO', porDarDeBaja: false };

/** La web puede llegar a producción antes que la API: sin el dato, el gimnasio cuenta como sin cobro. */
export const suscripcionDe = (gimnasio) => gimnasio.suscripcion || SIN_COBRO;

/** «en 5 días», «mañana», «hoy», «ayer», «hace 3 días» */
export const plazo = (dias) => {
  if (dias === 0) return 'hoy';
  if (dias > 0) return dias === 1 ? 'mañana' : `en ${plural(dias, 'día', 'días')}`;
  return dias === -1 ? 'ayer' : `hace ${plural(-dias, 'día', 'días')}`;
};

const ESTADOS = {
  SIN_COBRO: ['Sin cobro', 'neutro'],
  PRUEBA: ['En prueba', 'acento'],
  AL_DIA: ['Al día', 'ok'],
  POR_VENCER: ['Por vencer', 'aviso'],
  VENCIDO: ['Vencido', 'peligro'],
  SUSPENDIDO_POR_PAGO: ['Sin pagar', 'peligro'],
};

export const etiquetaSuscripcion = ({ estado, enPrueba, porDarDeBaja }) => {
  const [etiqueta, tono] = ESTADOS[estado] || [estado, 'neutro'];
  if (porDarDeBaja) return { etiqueta: 'Por dar de baja', tono };
  if (enPrueba && estado === 'POR_VENCER') return { etiqueta: 'Prueba por terminar', tono };
  if (enPrueba && estado === 'VENCIDO') return { etiqueta: 'Prueba terminada', tono };
  return { etiqueta, tono };
};

const suspendidoPorPago = (gimnasio) => suscripcionDe(gimnasio).estado === 'SUSPENDIDO_POR_PAGO';

export const estadoGimnasio = (gimnasio) => (gimnasio.activo && !suspendidoPorPago(gimnasio)
  ? { etiqueta: 'Activo', tono: 'ok' }
  : { etiqueta: 'Suspendido', tono: 'peligro' });

const motivoCobro = ({ estado, enPrueba, diasRestantes, porDarDeBaja }) => {
  const cobro = enPrueba ? 'La prueba' : 'El pago';
  if (estado === 'POR_VENCER') return `${cobro} ${enPrueba ? 'termina' : 'vence'} ${plazo(diasRestantes)}`;
  const vencio = `${cobro} ${enPrueba ? 'terminó' : 'venció'} ${plazo(diasRestantes)}`;
  if (estado === 'VENCIDO') return vencio;
  if (estado !== 'SUSPENDIDO_POR_PAGO') return '';
  return `${porDarDeBaja ? 'Por dar de baja' : 'Suspendido'}: ${vencio[0].toLowerCase()}${vencio.slice(1)}`;
};

const motivoInactividad = ({ ultimaActividad, fechaAlta }, ahora) => {
  const desde = ultimaActividad || fechaAlta;
  const dias = desde ? diasDesde(desde, ahora) : 0;
  if (dias < DIAS_SIN_ACTIVIDAD) return '';
  return ultimaActividad ? `Sin actividad ${plazo(-dias)}` : 'Sin actividad desde su alta';
};

/** Por qué hay que mirar este gimnasio, o null. El suspendido a mano no sale: ya se decidió. */
export const atencion = (gimnasio, ahora = new Date()) => {
  if (!gimnasio.activo) return null;
  const suscripcion = suscripcionDe(gimnasio);
  const cobro = motivoCobro(suscripcion);
  // Suspendido por pago, que nadie lo use es lo normal.
  const inactividad = suspendidoPorPago(gimnasio) ? '' : motivoInactividad(gimnasio, ahora);
  if (!cobro && !inactividad) return null;
  return {
    gimnasio,
    motivos: [cobro, inactividad].filter(Boolean),
    tono: cobro ? etiquetaSuscripcion(suscripcion).tono : 'neutro',
    urgencia: cobro ? suscripcion.diasRestantes : Infinity,
  };
};

export const necesitanAtencion = (gimnasios, ahora = new Date()) => gimnasios
  .map((gimnasio) => atencion(gimnasio, ahora))
  .filter(Boolean)
  .sort((a, b) => (a.urgencia === b.urgencia ? 0 : a.urgencia - b.urgencia));

const conEstado = (...estados) => (gimnasio) => estados.includes(suscripcionDe(gimnasio).estado);

export const FILTROS = [
  { valor: '', etiqueta: 'Todos', incluye: () => true },
  { valor: 'atencion', etiqueta: 'Necesitan atención', incluye: (gimnasio, ahora) => Boolean(atencion(gimnasio, ahora)) },
  { valor: 'al-dia', etiqueta: 'Al día', incluye: conEstado('AL_DIA') },
  { valor: 'prueba', etiqueta: 'En prueba', incluye: (gimnasio) => suscripcionDe(gimnasio).enPrueba },
  { valor: 'por-vencer', etiqueta: 'Por vencer', incluye: conEstado('POR_VENCER') },
  { valor: 'vencidos', etiqueta: 'Vencidos', incluye: conEstado('VENCIDO') },
  { valor: 'suspendidos', etiqueta: 'Suspendidos', incluye: (gimnasio) => estadoGimnasio(gimnasio).etiqueta === 'Suspendido' },
  { valor: 'sin-cobro', etiqueta: 'Sin cobro', incluye: conEstado('SIN_COBRO') },
];

const normal = (texto) => String(texto || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();

// El id completo de un gimnasio, o al menos su primer tramo: menos letras coincidirían por casualidad.
const LARGO_ID = 8;

/**
 * Busca un cliente por lo que se tenga a mano: su número («1001», «n.º 1001»), su id, el gimnasio, el
 * código, el plan, o el nombre o correo de un administrador. Cada palabra puede estar en un dato distinto.
 */
export const buscarClientes = (gimnasios, busqueda = '') => {
  const palabras = normal(busqueda).replace(/n\.?\s*º|#/g, ' ').split(/\s+/).filter(Boolean);
  return gimnasios.filter(({ id, numero, nombre, slug, plan, administradores = [] }) => {
    const datos = [nombre, slug, plan, ...administradores.flatMap((admin) => [admin.nombre, admin.correo])].map(normal);
    return palabras.every((palabra) => datos.some((dato) => dato.includes(palabra))
      || String(numero ?? '').startsWith(palabra)
      || (palabra.length >= LARGO_ID && normal(id).startsWith(palabra)));
  });
};

export const filtrarGimnasios = (gimnasios, { busqueda = '', filtro = '' }, ahora = new Date()) => {
  const { incluye } = FILTROS.find(({ valor }) => valor === filtro) || FILTROS[0];
  return buscarClientes(gimnasios, busqueda).filter((gimnasio) => incluye(gimnasio, ahora));
};

/** «Ana Pérez», o «Ana Pérez y 2 más». */
export const nombreAdministradores = ({ administradores = [] }) => {
  const [primero, ...resto] = administradores;
  if (!primero) return '';
  return resto.length ? `${primero.nombre} y ${resto.length} más` : primero.nombre;
};

/** Lo que todavía se puede devolver de un pago. */
export const porReembolsar = ({ monto, meses, reembolsos = [] }) => {
  const hechos = reembolsos.filter(({ anulado }) => !anulado);
  return {
    monto: Math.round((monto - hechos.reduce((suma, uno) => suma + uno.monto, 0)) * 100) / 100,
    meses: meses - hechos.reduce((suma, uno) => suma + uno.meses, 0),
    hay: hechos.length > 0,
  };
};

const ORDEN_ESTADO = ['SUSPENDIDO_POR_PAGO', 'VENCIDO', 'POR_VENCER', 'PRUEBA', 'AL_DIA', 'SIN_COBRO'];

/** Las columnas de la tabla, en orden. `dato` es por lo que se ordena; null va siempre al final. */
export const COLUMNAS = [
  { campo: 'nombre', etiqueta: 'Gimnasio', dato: (gimnasio) => gimnasio.nombre },
  { campo: 'estado', etiqueta: 'Estado', dato: (gimnasio) => estadoGimnasio(gimnasio).etiqueta },
  { campo: 'suscripcion', etiqueta: 'Suscripción', dato: (gimnasio) => ORDEN_ESTADO.indexOf(suscripcionDe(gimnasio).estado) },
  { campo: 'cobro', etiqueta: 'Próximo cobro', dato: (gimnasio) => suscripcionDe(gimnasio).proximoCobro },
  { campo: 'socios', etiqueta: 'Socios con acceso', numero: true, mayorPrimero: true, dato: (gimnasio) => gimnasio.sociosConAccesoHoy },
  { campo: 'sucursales', etiqueta: 'Sucursales', numero: true, mayorPrimero: true, dato: (gimnasio) => gimnasio.sucursales },
  { campo: 'actividad', etiqueta: 'Última actividad', mayorPrimero: true, dato: (gimnasio) => gimnasio.ultimaActividad },
];

const comparar = (a, b) => (typeof a === 'number' ? a - b : String(a).localeCompare(String(b), 'es'));

export const ordenarGimnasios = (gimnasios, campo = 'nombre', descendente = false) => {
  const { dato } = COLUMNAS.find((columna) => columna.campo === campo) || COLUMNAS[0];
  return [...gimnasios].sort((a, b) => {
    const [x, y] = [dato(a) ?? null, dato(b) ?? null];
    if (x === null || y === null) return (x === null) - (y === null);
    return (descendente ? -1 : 1) * comparar(x, y) || comparar(a.nombre, b.nombre);
  });
};
