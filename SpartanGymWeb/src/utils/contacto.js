// Los datos de ejemplo con que nace un gimnasio no son un contacto: si no los cambió, no se muestran.
const CORREOS_DE_EJEMPLO = ['admin@saasgym.com', 'admin@spartangym.com'];

/** El correo y el teléfono reales del gimnasio; vacío el que falte o siga siendo de ejemplo. */
export const obtenerContacto = ({ email, phone } = {}) => {
  const correo = String(email || '').trim();
  const telefono = String(phone || '').trim();
  const digitos = telefono.replace(/\D/g, '');
  return {
    correo: correo.includes('@') && !CORREOS_DE_EJEMPLO.includes(correo.toLowerCase()) ? correo : '',
    telefono: digitos.length >= 7 && !/0{7}$/.test(digitos) ? telefono : '',
  };
};

/** Las líneas de contacto de una factura. El dato que falta no deja una línea en blanco. */
export const lineasContacto = (configuracion) => {
  const { correo, telefono } = obtenerContacto(configuracion);
  return [correo, telefono].filter(Boolean);
};
