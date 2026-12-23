import { useEffect } from 'react';

/**
 * Los bloques marcados con `data-aparece` entran suave la primera vez que se llega a ellos. Nada nace
 * oculto: aquí se esconden solo los que están más abajo de la pantalla y solo si hay quien los vuelva a
 * mostrar. Si esto no corre, o la persona pidió menos movimiento, se ven desde el principio.
 */
const useAparicion = () => {
  useEffect(() => {
    if (!('IntersectionObserver' in window) || !window.matchMedia?.('(prefers-reduced-motion: no-preference)').matches) return undefined;
    const observador = new IntersectionObserver((entradas) => entradas.forEach(({ isIntersecting, target }) => {
      if (!isIntersecting) return;
      target.dataset.aparece = 'lista';
      observador.unobserve(target);
    }), { rootMargin: '0px 0px -10% 0px' });
    const bloques = [...document.querySelectorAll('.pg [data-aparece]')].filter((bloque) => bloque.getBoundingClientRect().top > window.innerHeight);
    bloques.forEach((bloque) => {
      bloque.dataset.aparece = 'espera';
      observador.observe(bloque);
    });
    return () => {
      observador.disconnect();
      bloques.forEach((bloque) => { bloque.dataset.aparece = 'lista'; });
    };
  }, []);
};

export default useAparicion;
