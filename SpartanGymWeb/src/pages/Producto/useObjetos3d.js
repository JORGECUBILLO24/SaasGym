import { useEffect } from 'react';

/**
 * Cambia las imágenes de los objetos por la escena en 3D, cuando la portada ya cargó. Con menos movimiento,
 * con ahorro de datos o sin tarjeta gráfica no se descarga nada y quedan las imágenes.
 */
const useObjetos3d = () => {
  useEffect(() => {
    const quieto = window.matchMedia?.('(prefers-reduced-motion: reduce)');
    if (!quieto || quieto.matches || navigator.connection?.saveData || !window.WebGL2RenderingContext) return undefined;
    let vigente = true;
    let quitar = null;
    const parar = () => { vigente = false; quitar?.(); quitar = null; };
    const empezar = async () => {
      try {
        const { crearEscena } = await import('./escena3d');
        const listo = vigente && await crearEscena(document.querySelector('.pg'), () => vigente);
        if (vigente) quitar = listo;
        else listo?.();
      } catch {
        // Sin conexión o sin memoria: la portada ya está completa con las imágenes.
      }
    };
    const espera = setTimeout(empezar, 300);
    quieto.addEventListener('change', parar);
    return () => {
      clearTimeout(espera);
      quieto.removeEventListener('change', parar);
      parar();
    };
  }, []);
};

export default useObjetos3d;
