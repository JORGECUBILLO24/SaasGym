import { crearPaletaApariencia } from '../../utils/configuracionApp';

const paleta = crearPaletaApariencia();

/**
 * Los colores de la plataforma, puestos en su propia página: en el documento pueden quedar los del
 * último gimnasio que se abrió en este navegador.
 */
export const COLORES_PLATAFORMA = {
  '--accent-color': paleta.accentColor,
  '--accent-hover-color': paleta.accentHoverColor,
  '--accent-soft-color': paleta.accentSoftColor,
  '--accent-rgb': paleta.accentRgb,
};
