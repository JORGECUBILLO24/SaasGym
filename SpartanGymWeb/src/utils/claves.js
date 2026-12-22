/** Las mismas reglas de la API (ValidacionCuenta.password). La lista de claves muy usadas la revisa solo ella. */
export const REQUISITOS_CLAVE = [
  { texto: 'Al menos 8 caracteres', cumple: (clave) => clave.length >= 8 },
  { texto: 'No es un mismo carácter repetido', cumple: (clave) => new Set(clave).size > 1 },
];

export const errorDeClave = (clave) => {
  if (!clave) return 'Escribe una contraseña.';
  if (clave.length < 8) return 'La contraseña debe tener al menos 8 caracteres.';
  // BCrypt no admite más de 72 bytes; las tildes y los emojis ocupan más de uno.
  if (new TextEncoder().encode(clave).length > 72) return 'La contraseña es demasiado larga: usa hasta 72 caracteres.';
  if (!clave.trim() || new Set(clave).size === 1) return 'La contraseña no puede ser un mismo carácter repetido.';
  return '';
};

export const errorDeCorreo = (correo) => {
  const valor = correo.trim();
  if (!valor) return 'Escribe tu correo.';
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(valor) && valor.length <= 100 ? '' : 'Revisa el correo: debe ser como nombre@ejemplo.com.';
};
