import { useLayoutEffect } from 'react';
import { MOVIMIENTOS } from './movimientos';

/** Cuánto tarda en alcanzar al dedo o a la rueda, en milisegundos. Es lo que da la inercia. */
const INERCIA = 110;

/** Dónde está un elemento en la página, sin contar lo que lo mueven las animaciones. */
const arribaDe = (elemento) => {
  let arriba = 0;
  for (let nodo = elemento; nodo; nodo = nodo.offsetParent) arriba += nodo.offsetTop;
  return arriba;
};

/** De qué punto a qué punto del desplazamiento corre un tramo. */
export const limites = (tramo, arriba, alto, pantalla) => ({
  sale: [arriba, arriba + pantalla],
  entra: [arriba - pantalla, arriba],
  fija: [arriba, arriba + alto - pantalla],
  cruza: [arriba - pantalla, arriba + alto],
})[tramo];

const valor = (dato, i, comun) => (typeof dato === 'function' ? dato(i) : dato ?? comun);

/**
 * Mueve la portada al bajar, con inercia y en cualquier navegador: cada regla es una animación en pausa a la
 * que se le dice en qué punto va. Mientras corre, `.pg` lleva `data-movimiento`. Con menos movimiento no se
 * activa y todo se queda en su lugar.
 */
const useMovimiento = () => {
  useLayoutEffect(() => {
    const raiz = document.querySelector('.pg');
    if (!raiz?.animate || !window.matchMedia || !('ResizeObserver' in window)) return undefined;
    const quieto = window.matchMedia('(prefers-reduced-motion: reduce)');
    const altoSuficiente = window.matchMedia('(min-height: 40rem)');
    const ancho = window.matchMedia('(min-width: 860px)');
    let piezas = [];
    let suave = window.scrollY;
    let antes = 0;
    let cuadro = 0;

    const pintar = (ahora) => {
      const meta = window.scrollY;
      // Un salto grande (un enlace a otra sección) no se persigue: se llega de una vez.
      if (Math.abs(meta - suave) > window.innerHeight * 2.5) suave = meta;
      suave += (meta - suave) * (1 - Math.exp(-(antes ? Math.min(ahora - antes, 60) : 16) / INERCIA));
      if (Math.abs(meta - suave) < 0.3) suave = meta;
      antes = ahora;
      piezas.forEach((pieza) => {
        const avance = Math.min(1, Math.max(0, (suave - pieza.inicio) / (pieza.fin - pieza.inicio)));
        if (avance === pieza.avance) return;
        pieza.avance = avance;
        pieza.animacion.currentTime = avance * 1000;
      });
      cuadro = suave === meta ? 0 : requestAnimationFrame(pintar);
    };
    const pedir = () => {
      if (cuadro) return;
      antes = 0;
      cuadro = requestAnimationFrame(pintar);
    };

    const medir = () => {
      const pantalla = window.innerHeight;
      piezas.forEach((pieza) => {
        const [a, b] = limites(pieza.tramo, arribaDe(pieza.sobre), pieza.sobre.offsetHeight, pantalla);
        const largo = Math.max(1, b - a);
        pieza.inicio = a + largo * pieza.desde;
        pieza.fin = a + largo * pieza.hasta;
        pieza.avance = -1;
      });
      pedir();
    };

    const quitar = () => {
      piezas.forEach(({ animacion }) => animacion.cancel());
      piezas = [];
      delete raiz.dataset.movimiento;
    };
    const poner = () => {
      quitar();
      if (quieto.matches) return;
      raiz.dataset.movimiento = '';
      piezas = MOVIMIENTOS.filter((regla) => (!regla.alto || altoSuficiente.matches) && (!regla.ancho || ancho.matches)).flatMap(({ que, en, tramo, desde, hasta, cuadros }) => (
        [...raiz.querySelectorAll(que)].map((elemento, i) => {
          const animacion = elemento.animate(cuadros, { duration: 1000, fill: 'both' });
          animacion.pause();
          return { animacion, tramo, sobre: en ? elemento.closest(en) ?? raiz.querySelector(en) : elemento, desde: valor(desde, i, 0), hasta: valor(hasta, i, 1) };
        })
      ));
      medir();
    };

    poner();
    const tamano = new ResizeObserver(medir);
    tamano.observe(raiz);
    window.addEventListener('scroll', pedir, { passive: true });
    window.addEventListener('resize', medir);
    [quieto, altoSuficiente, ancho].forEach((consulta) => consulta.addEventListener('change', poner));
    return () => {
      cancelAnimationFrame(cuadro);
      quitar();
      tamano.disconnect();
      window.removeEventListener('scroll', pedir);
      window.removeEventListener('resize', medir);
      [quieto, altoSuficiente, ancho].forEach((consulta) => consulta.removeEventListener('change', poner));
    };
  }, []);
};

export default useMovimiento;
