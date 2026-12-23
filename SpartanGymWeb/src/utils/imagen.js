const leerArchivoComoDataUrl = (archivo) =>
  new Promise((resolver, rechazar) => {
    const lector = new FileReader();
    lector.onload = () => resolver(lector.result);
    lector.onerror = rechazar;
    lector.readAsDataURL(archivo);
  });

const cargarImagen = (src) =>
  new Promise((resolver, rechazar) => {
    const imagen = new window.Image();
    imagen.onload = () => resolver(imagen);
    imagen.onerror = rechazar;
    imagen.src = src;
  });

export const prepararImagen = async (
  archivo,
  { maxLado = 720, calidad = 0.86, maxBytesEntrada = 3 * 1024 * 1024 } = {}
) => {
  if (!archivo?.type?.startsWith('image/')) {
    throw new Error('Selecciona un archivo de imagen válido.');
  }
  if (archivo.size > maxBytesEntrada) {
    const mb = Math.round(maxBytesEntrada / (1024 * 1024));
    throw new Error(`La imagen no debe superar ${mb} MB.`);
  }

  // SVG no se acepta: puede llevar scripts y la API lo rechaza.
  if (archivo.type === 'image/svg+xml') {
    throw new Error('Usa una imagen PNG, JPG o WEBP (SVG no está permitido).');
  }
  const dataUrl = await leerArchivoComoDataUrl(archivo);
  if (typeof document === 'undefined') {
    return dataUrl;
  }

  const imagen = await cargarImagen(dataUrl);
  const escala = Math.min(1, maxLado / imagen.width, maxLado / imagen.height);
  const ancho = Math.max(1, Math.round(imagen.width * escala));
  const alto = Math.max(1, Math.round(imagen.height * escala));
  const canvas = document.createElement('canvas');
  const contexto = canvas.getContext('2d');
  canvas.width = ancho;
  canvas.height = alto;
  contexto.drawImage(imagen, 0, 0, ancho, alto);

  return canvas.toDataURL('image/webp', calidad);
};

/**
 * Una foto para la página pública: más grande que las demás imágenes, y con peso máximo. Si con buena
 * calidad se pasa, baja la calidad y luego el tamaño.
 */
export const prepararFoto = async (archivo, { maxLado, maxCaracteres }) => {
  if (!['image/png', 'image/jpeg', 'image/webp'].includes(archivo?.type)) throw new Error('Usa una foto PNG, JPG o WEBP.');
  if (archivo.size > 12 * 1024 * 1024) throw new Error('La foto no debe superar 12 MB.');

  let imagen;
  try {
    imagen = await cargarImagen(await leerArchivoComoDataUrl(archivo));
  } catch {
    throw new Error('No se pudo leer la foto. Prueba con otra.');
  }
  for (const [escala, calidad] of [[1, 0.82], [1, 0.68], [0.75, 0.68], [0.55, 0.6]]) {
    const lado = maxLado * escala;
    const razon = Math.min(1, lado / imagen.width, lado / imagen.height);
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round(imagen.width * razon));
    canvas.height = Math.max(1, Math.round(imagen.height * razon));
    canvas.getContext('2d').drawImage(imagen, 0, 0, canvas.width, canvas.height);
    // Safari no escribe WEBP y devuelve PNG, que pesa mucho más: ahí va JPG.
    const webp = canvas.toDataURL('image/webp', calidad);
    const foto = webp.startsWith('data:image/webp') ? webp : canvas.toDataURL('image/jpeg', calidad);
    if (foto.length <= maxCaracteres) return foto;
  }
  throw new Error('La foto pesa demasiado. Prueba con otra.');
};
