import dominadas from '../assets/gimnasio/acceso.webp';
import mancuernas from '../assets/gimnasio/mancuernas.webp';
import manos from '../assets/gimnasio/manos.webp';
import piso from '../assets/gimnasio/piso.webp';
import salon from '../assets/gimnasio/salon.webp';
import sentadilla from '../assets/gimnasio/sentadilla.webp';

/**
 * Fotos de gimnasio de la portada y de las pantallas de acceso. Autores y licencias: DESIGN-REVIEW.md.
 * `encuadre` y `encuadreBanda` son el punto que se conserva en el panel lateral y en la banda del celular.
 */
export const FOTOS = {
  dominadas: { src: dominadas, encuadre: '50% 50%', encuadreBanda: '50% 9%' },
  mancuernas: { src: mancuernas, encuadre: '50% 50%', encuadreBanda: '50% 40%' },
  manos: { src: manos, encuadre: '36% 50%', encuadreBanda: '30% 78%' },
  piso: { src: piso, encuadre: '38% 50%', encuadreBanda: '40% 45%' },
  salon: { src: salon, encuadre: '62% 50%', encuadreBanda: '50% 62%' },
  sentadilla: { src: sentadilla, encuadre: '45% 50%', encuadreBanda: '50% 28%' },
};
