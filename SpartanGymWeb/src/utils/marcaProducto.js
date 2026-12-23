/**
 * El producto, no un gimnasio. El nombre puede cambiar: solo se escribe aquí, y de aquí lo toman la
 * portada, las páginas legales, la pestaña del navegador e index.html.
 */
export const NOMBRE_PRODUCTO = 'SaasGym';
export const LEMA_PRODUCTO = 'Todo tu gimnasio, en orden.';
export const DESCRIPCION_PRODUCTO = 'Plataforma para gimnasios de Nicaragua: socios, membresías, entrada con QR, ventas, inventario y rutinas.';

/**
 * Contacto de ventas y soporte. Vacío a propósito hasta que esté decidido: sin correo ni WhatsApp no
 * se muestran «Pedir una demo» ni «Contacto». WhatsApp va con código de país, solo dígitos.
 */
export const CONTACTO_PRODUCTO = { correo: '', whatsapp: '' };

/**
 * Privacidad, Términos y Cookies son borradores: hasta que los revise un abogado, los pies los muestran
 * sin enlace y sus direcciones llevan al inicio. Para publicarlos basta con poner `true` aquí.
 */
export const LEGALES_ACTIVAS = false;

/** La columna «Legal» de los pies: [texto, destino], sin destino mientras no estén publicadas. */
export const enlacesLegales = (activas = LEGALES_ACTIVAS) => [
  ['Privacidad', activas && '/privacidad'],
  ['Términos y condiciones', activas && '/terminos'],
  ['Cookies', activas && '/cookies'],
];

/** Los medios que sí están puestos, en el orden en que se ofrecen. */
export const mediosDeContacto = ({ correo = '', whatsapp = '' } = {}) => {
  const digitos = whatsapp.replace(/\D/g, '');
  const mensaje = encodeURIComponent(`Hola, quiero una demo de ${NOMBRE_PRODUCTO} para mi gimnasio.`);
  return [
    digitos && { tipo: 'WhatsApp', texto: `+${digitos}`, enlace: `https://wa.me/${digitos}`, demo: `https://wa.me/${digitos}?text=${mensaje}` },
    correo.includes('@') && { tipo: 'Correo', texto: correo, enlace: `mailto:${correo}`, demo: `mailto:${correo}?subject=${encodeURIComponent(`Demo de ${NOMBRE_PRODUCTO}`)}` },
  ].filter(Boolean);
};

/** Páginas del producto y de cada gimnasio: ninguna usa la marca guardada del último gimnasio. */
export const esPaginaDelProducto = (ruta) => /^\/(privacidad|terminos|cookies)?\/?$/.test(ruta);
export const esPaginaDeGimnasio = (ruta) => /^\/g(\/|$)/.test(ruta);
