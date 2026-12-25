import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';
import inicioClaro from './capturas/inicio-claro.webp';
import inicioOscuro from './capturas/inicio-oscuro.webp';
import inventarioClaro from './capturas/inventario-claro.webp';
import inventarioOscuro from './capturas/inventario-oscuro.webp';
import qrClaro from './capturas/qr-claro.webp';
import qrOscuro from './capturas/qr-oscuro.webp';
import appClaro from './capturas/app-claro.webp';
import appOscuro from './capturas/app-oscuro.webp';
import appAbre from './capturas/app-abre.webp';
import appRutina from './capturas/app-rutina.webp';
import sociosClaro from './capturas/socios-claro.webp';
import sociosOscuro from './capturas/socios-oscuro.webp';
import { FOTOS } from '../../utils/fotosGimnasio';

export const CAPTURA_INICIO = {
  claro: inicioClaro,
  oscuro: inicioOscuro,
  ancho: 1600,
  alto: 1000,
  alt: 'Inicio del administrador: pendientes, membresías por vencer y productos por reponer',
};

export const PROBLEMAS = [
  {
    hoy: 'La asistencia y los pagos están en un cuaderno o en varias hojas de Excel.',
    con: 'Cada socio tiene una ficha con sus datos, su plan, sus pagos y sus entradas.',
  },
  {
    hoy: 'Te enteras de que una membresía venció cuando el socio ya está entrenando.',
    con: 'El sistema revisa la membresía en cada entrada y te muestra cuáles vencen en los próximos 15 días.',
  },
  {
    hoy: 'Falta producto en la vitrina y nadie sabe si se vendió o se perdió.',
    con: 'Cada venta descuenta del inventario, y lo que se está acabando aparece en el inicio.',
  },
  {
    hoy: 'La rutina va en un papel o en un mensaje que el socio no encuentra.',
    con: 'El entrenador la asigna desde la web y el socio la abre en su teléfono.',
  },
];

/** Las tareas que se encienden junto a la mancuerna. */
export const CARGAS = [
  { titulo: 'Socios', texto: 'cada uno con su ficha', objeto: 'credencial' },
  { titulo: 'Cobros', texto: 'con su factura', objeto: 'monedas' },
  { titulo: 'Entrada', texto: 'con código QR', objeto: 'qr' },
  { titulo: 'Inventario', texto: 'baja con cada venta', objeto: 'tarro' },
  { titulo: 'Rutinas', texto: 'en el teléfono del socio', objeto: 'cronometro' },
];

export const FUNCIONES = [
  {
    id: 'socios',
    titulo: 'Socios y membresías',
    texto: 'Registra a un socio, elige su plan y cobra en la misma visita. Luego lo encuentras por nombre o por cédula.',
    puntos: [
      'Planes con el precio y la duración que tú pongas',
      'Cobros en la moneda de tu gimnasio, con su factura',
      'Transferencias con comprobante, para que las apruebes',
    ],
    captura: { claro: sociosClaro, oscuro: sociosOscuro, ancho: 1200, alto: 979, alt: 'Ficha de un socio con su membresía, su racha de asistencia y sus últimas entradas' },
    foto: FOTOS.mancuernas.src,
    objetos: ['credencial', 'monedas'],
  },
  {
    id: 'entrada',
    titulo: 'Entrada con QR',
    texto: 'Recepción muestra un código que cambia cada poco. El socio lo escanea con la app y el sistema dice si puede pasar.',
    puntos: [
      'Avisa si la membresía venció o está suspendida',
      'Una segunda pantalla puede mirar hacia la puerta',
      'Quien no lleva teléfono entra por su nombre',
    ],
    captura: { claro: qrClaro, oscuro: qrOscuro, ancho: 1200, alto: 849, alt: 'Pantalla de recepción con el código QR y el tiempo que le queda' },
    foto: FOTOS.salon.src,
    objetos: ['qr'],
  },
  {
    id: 'ventas',
    titulo: 'Ventas e inventario',
    texto: 'Vende agua, suplementos o accesorios desde el mostrador. Las existencias bajan solas, por sucursal.',
    puntos: [
      'Aviso de productos con pocas existencias',
      'Preparados que descuentan sus ingredientes',
      'Pedidos que el socio hace en la app y retira en recepción',
    ],
    captura: { claro: inventarioClaro, oscuro: inventarioOscuro, ancho: 1200, alto: 874, alt: 'Catálogo de productos con categoría, sucursal, existencias y precio' },
    foto: FOTOS.manos.src,
    objetos: ['termo', 'tarro'],
  },
  {
    id: 'app',
    titulo: 'Rutinas y app',
    texto: 'Arma la rutina con ejercicios de la biblioteca y asígnala a un socio o a todos. Ellos la siguen desde la app para Android y le escriben a su entrenador.',
    puntos: [
      'Abre la app y ve su plan del día',
      'Entra a su rutina, con series y repeticiones',
      'Marca lo que hizo y ve cuánto lleva de la semana',
    ],
    // Las pantallas que pasan antes de la captura, una por cada punto menos el último.
    pantallas: [appAbre, appRutina],
    captura: { claro: appClaro, oscuro: appOscuro, ancho: 810, alto: 1755, alt: 'La app en un teléfono, con la rutina de hoy, sus ejercicios y la mitad de la semana hecha' },
    foto: FOTOS.piso.src,
    objetos: ['cronometro'],
  },
];

export const PASOS = [
  { titulo: 'Damos de alta tu gimnasio', texto: 'Con su nombre, su código y su primera sucursal.' },
  { titulo: 'Entras como administrador', texto: 'Recibes un enlace de un solo uso para elegir tu contraseña.' },
  { titulo: 'Pones lo tuyo', texto: 'Logo, colores, moneda, horario, planes y productos.' },
  { titulo: 'Registras a tu gente', texto: 'Tu equipo y tus socios. Desde ese día ya pueden entrar con QR.' },
];

export const PREGUNTAS = [
  {
    pregunta: '¿Tengo que instalar algo?',
    respuesta: 'No para administrar: el panel se abre en el navegador de la computadora, la tableta o el teléfono. Los socios y los entrenadores usan la app.',
  },
  {
    pregunta: '¿La app funciona en iPhone?',
    respuesta: 'Por ahora la app es solo para Android. Un socio con iPhone puede entrar igual: recepción lo busca por su nombre.',
  },
  {
    pregunta: 'Tengo más de una sucursal. ¿Sirve?',
    respuesta: 'Sí. Cada sucursal tiene su personal, su horario y su inventario, y el administrador ve todas.',
  },
  {
    pregunta: '¿Puedo cobrar en córdobas y en dólares?',
    respuesta: 'Cada gimnasio elige su moneda: córdobas o dólares. En una venta en efectivo puedes recibir la otra, con el tipo de cambio que indiques.',
  },
  {
    pregunta: '¿El sistema le cobra la tarjeta al socio?',
    respuesta: 'No. Tú cobras como siempre, en efectivo, con tarjeta o por transferencia, y el pago queda registrado con su factura.',
  },
  {
    pregunta: '¿Otro gimnasio puede ver mis datos?',
    respuesta: `No. En ${NOMBRE_PRODUCTO} cada gimnasio solo ve lo suyo, y dentro del tuyo cada persona ve lo que le toca a su rol.`,
  },
];
