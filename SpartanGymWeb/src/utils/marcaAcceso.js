import { useMemo } from 'react';
import { authStorage } from '../services/api';
import { obtenerNombreGimnasio, useConfiguracionApp } from './configuracionApp';
import { obtenerLogosApp } from './logosApp';
import { estiloDeMarca, useMarcaGimnasio } from './marcaGimnasio';
import { NOMBRE_PRODUCTO } from './marcaProducto';

const AZUL_PRODUCTO = { accentColor: '#1f5cb8' };

/** Blanco si se lee sobre el color (4.5:1); si no, negro. */
export const textoSobre = (hex) => {
  const [r, g, b] = [1, 3, 5]
    .map((i) => Number.parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 1.05 / (0.2126 * r + 0.7152 * g + 0.0722 * b + 0.05) >= 4.5 ? '#ffffff' : '#000000';
};

const estiloCon = (configuracion) => {
  const estilo = estiloDeMarca(configuracion);
  return { ...estilo, '--acceso-sobre-acento': textoSobre(estilo['--accent-color']) };
};

export const MARCA_PRODUCTO = { nombre: NOMBRE_PRODUCTO, logo: '', esProducto: true, estado: 'lista', estilo: estiloCon(AZUL_PRODUCTO) };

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
    return { nombre: obtenerNombreGimnasio(actual), logo: logos.acceso || logos.principal, esProducto: false, estado, estilo: estiloCon(actual) };
  }, [configuracion, estado, guardada, recordado, slug]);
};
