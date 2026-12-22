import { useCallback, useEffect, useState } from 'react';

/** Qué decirle a la persona según el fallo. Sin `status` no hubo respuesta: es la conexión. */
const explicar = (error) => {
  if (navigator.onLine === false) return 'No hay conexión a internet.';
  if (!error?.status) return 'No se pudo llegar al servidor. Revisa tu conexión; si acaba de arrancar, puede tardar un minuto.';
  if (error.status === 403) return 'Tu cuenta no tiene permiso para ver esto.';
  return error.status >= 500 ? 'El servidor tuvo un problema. Espera un momento y vuelve a intentarlo.' : error.message;
};

/**
 * Pide los datos de una pantalla y lleva su estado: 'cargando', 'listo' o 'error'.
 *
 * @param cargar función estable (useCallback) que pide los datos y los guarda; se llama al montar y si cambia
 * @returns reintentar(): vuelve a pedirlos con la silueta a la vista. recargar(): los pide sin quitar lo
 *          que ya se ve, después de guardar algo; si falla, la pantalla pasa a 'error'.
 */
export const useCarga = (cargar) => {
  const [carga, setCarga] = useState({ de: cargar, estado: 'cargando', detalle: '' });

  const recargar = useCallback(async () => {
    try {
      await cargar();
      setCarga({ de: cargar, estado: 'listo', detalle: '' });
    } catch (error) {
      setCarga({ de: cargar, estado: 'error', detalle: explicar(error) });
    }
  }, [cargar]);

  const reintentar = useCallback(() => {
    setCarga({ de: cargar, estado: 'cargando', detalle: '' });
    return recargar();
  }, [cargar, recargar]);

  useEffect(() => {
    let vigente = true;
    Promise.resolve()
      .then(cargar)
      .then(() => vigente && setCarga({ de: cargar, estado: 'listo', detalle: '' }))
      .catch((error) => vigente && setCarga({ de: cargar, estado: 'error', detalle: explicar(error) }));
    return () => { vigente = false; };
  }, [cargar]);

  // Si lo que se pide cambió (otro mes, por ejemplo), lo anterior ya no vale.
  const vale = carga.de === cargar;
  return { estado: vale ? carga.estado : 'cargando', detalle: vale ? carga.detalle : '', recargar, reintentar };
};
