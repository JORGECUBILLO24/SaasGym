/** Contraseña temporal al azar para una cuenta del personal. */
export const crearClaveTemporal = () => {
  const bytes = new Uint8Array(12);
  crypto.getRandomValues(bytes);
  return `${Array.from(bytes, (byte) => (byte % 36).toString(36)).join('')}Gym!`;
};
