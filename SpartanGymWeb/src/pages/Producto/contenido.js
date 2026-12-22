import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';
import inicioClaro from './capturas/inicio-claro.webp';
import inicioOscuro from './capturas/inicio-oscuro.webp';
import inventarioClaro from './capturas/inventario-claro.webp';
import inventarioOscuro from './capturas/inventario-oscuro.webp';
import qrClaro from './capturas/qr-claro.webp';
import qrOscuro from './capturas/qr-oscuro.webp';
import rutinasClaro from './capturas/rutinas-claro.webp';
import rutinasOscuro from './capturas/rutinas-oscuro.webp';
import sociosClaro from './capturas/socios-claro.webp';
import sociosOscuro from './capturas/socios-oscuro.webp';

export const CAPTURA_INICIO = {
  claro: inicioClaro,
  oscuro: inicioOscuro,
  ancho: 1600,
  alto: 1000,
  alt: 'Inicio del administrador: socios activos, ingresos del mes, membresías por vencer y pendientes',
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
    captura: { claro: sociosClaro, oscuro: sociosOscuro, ancho: 1200, alto: 945, alt: 'Ficha de un socio con su membresía, su racha de asistencia y sus últimas entradas' },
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
  },
  {
    id: 'app',
    titulo: 'Rutinas y app',
    texto: 'Arma la rutina con ejercicios de la biblioteca y asígnala a un socio o a todos. Ellos la siguen desde la app para Android.',
    puntos: [
      'Series, repeticiones, peso y descanso por ejercicio',
      'El socio registra lo que hizo y ve su asistencia',
      'Mensajes entre el socio y su entrenador',
    ],
    captura: { claro: rutinasClaro, oscuro: rutinasOscuro, ancho: 1200, alto: 1019, alt: 'Ejercicio de una rutina con series, repeticiones, peso y descanso' },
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
