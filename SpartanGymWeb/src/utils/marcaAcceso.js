import { useMemo } from 'react';
import { authStorage } from '../services/api';
import { obtenerNombreGimnasio, useConfiguracionApp } from './configuracionApp';
import { obtenerLogosApp } from './logosApp';
import { estiloDeMarca, useMarcaGimnasio } from './marcaGimnasio';
import { NOMBRE_PRODUCTO } from './marcaProducto';

const AZUL_PRODUCTO = { accentColor: '#1f5cb8' };

export const MARCA_PRODUCTO = { nombre: NOMBRE_PRODUCTO, logo: '', fondo: '', esProducto: true, estado: 'lista', estilo: estiloDeMarca(AZUL_PRODUCTO) };

/**
 * Marca de las pantallas de acceso: la del gimnasio de `slug` y, si no se conoce ninguno, la del
 * producto. La que ya recuerda el navegador se usa mientras llega, para que la página no parpadee.
 */
export const useMarcaAcceso = (slug) => {
  const { estado, configuracion } = useMarcaGimnasio(slug);
  const guardada = useConfiguracionApp();
  const recordado = authStorage.getGymSlugConocido();

  return useMemo(() => {
    // Sin nada guardado, la configuración por defecto trae el nombre del producto: no es de un gimnasio.
    const sirveLaGuardada = slug && slug === recordado && estado !== 'no-existe'
      && obtenerNombreGimnasio(guardada).toLowerCase() !== NOMBRE_PRODUCTO.toLowerCase();
    const actual = configuracion || (sirveLaGuardada ? guardada : null);
    if (!actual) return { ...MARCA_PRODUCTO, estado: slug ? estado : 'lista' };
    const logos = obtenerLogosApp(actual);
    return { nombre: obtenerNombreGimnasio(actual), logo: logos.acceso || logos.principal, fondo: actual.fondoLogin || '', esProducto: false, estado, estilo: estiloDeMarca(actual) };
  }, [configuracion, estado, guardada, recordado, slug]);
};
