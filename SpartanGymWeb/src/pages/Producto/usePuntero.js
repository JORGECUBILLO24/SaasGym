import { useEffect } from 'react';

/**
 * En las secciones con `data-puntero`, los objetos 3D se corren un poco según dónde esté el ratón. Solo
 * escribe dos variables de CSS (de -1 a 1), una vez por cuadro. Con dedo o con menos movimiento no hace nada.
 */
const usePuntero = () => {
  useEffect(() => {
    if (!window.matchMedia?.('(hover:hover) and (pointer:fine) and (prefers-reduced-motion:no-preference)').matches) return undefined;
    let cuadro = 0;
    const mover = ({ target, clientX, clientY }) => {
      const seccion = target.closest?.('[data-puntero]');
      if (!seccion) return;
      cancelAnimationFrame(cuadro);
      cuadro = requestAnimationFrame(() => {
        seccion.style.setProperty('--px', ((clientX / window.innerWidth) * 2 - 1).toFixed(3));
        seccion.style.setProperty('--py', ((clientY / window.innerHeight) * 2 - 1).toFixed(3));
      });
    };
    window.addEventListener('pointermove', mover, { passive: true });
    return () => {
      cancelAnimationFrame(cuadro);
      window.removeEventListener('pointermove', mover);
    };
  }, []);
};

export default usePuntero;
