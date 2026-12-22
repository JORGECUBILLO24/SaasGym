import { imagenApi } from '../services/api';
import { NOMBRE_PRODUCTO } from './marcaProducto';
import { obtenerNombreGimnasio, useConfiguracionApp } from './configuracionApp';

const LogoAccesoDefecto = imagenApi('logo-saasgym.svg');
const LogoPrincipalDefecto = imagenApi('logo-saasgym-horizontal.svg');
const FondoLoginDefecto = imagenApi('fondo_login.webp');

export const LOGOS_APP_DEFECTO = {
  principal: LogoPrincipalDefecto,
  acceso: LogoAccesoDefecto,
  fondoLogin: FondoLoginDefecto,
};

const correspondeAlNombreActual = (logo, nombreGuardado, nombreActual) => {
  if (!logo) return false;
  if (!nombreGuardado) return nombreActual.toLowerCase() === NOMBRE_PRODUCTO.toLowerCase();
  return String(nombreGuardado).trim().toLowerCase() === nombreActual.trim().toLowerCase();
};

export const obtenerLogosApp = (configuracion = {}) => {
  const nombre = obtenerNombreGimnasio(configuracion);
  const logoPrincipalValido = correspondeAlNombreActual(configuracion.logoPrincipal, configuracion.logoPrincipalNombre, nombre);
  const logoAccesoValido = correspondeAlNombreActual(configuracion.logoAcceso, configuracion.logoAccesoNombre, nombre);
  const esMarcaPredeterminada = nombre.toLowerCase() === NOMBRE_PRODUCTO.toLowerCase();
  const principal = logoPrincipalValido
    ? configuracion.logoPrincipal
    : esMarcaPredeterminada ? LOGOS_APP_DEFECTO.principal : '';
  const acceso = logoAccesoValido
    ? configuracion.logoAcceso
    : principal || (esMarcaPredeterminada ? LOGOS_APP_DEFECTO.acceso : '');

  return {
    principal,
    acceso,
    fondoLogin: configuracion.fondoLogin || LOGOS_APP_DEFECTO.fondoLogin,
  };
};

/**
 * Cada logo se muestra solo si lleva el nombre con el que se subió. Al cambiar el nombre, los que se
 * estaban mostrando pasan al nuevo: si no, desaparecerían de la web, la app y los correos.
 */
export const conservarLogosAlRenombrar = (configuracion, nombreGuardado) => {
  const anterior = obtenerNombreGimnasio({ gymName: nombreGuardado });
  const nuevo = obtenerNombreGimnasio(configuracion);
  if (anterior === nuevo) return configuracion;

  const renombrado = { ...configuracion };
  const logos = ['logoPrincipal', 'logoAcceso'];
  // El de la app lleva el nombre de la app; el del gimnasio, solo cuando la app no tiene uno propio.
  if (!String(configuracion.appName || '').trim()) logos.push('appLogo');
  logos.forEach((logo) => {
    if (correspondeAlNombreActual(configuracion[logo], configuracion[`${logo}Nombre`], anterior)) {
      renombrado[`${logo}Nombre`] = nuevo;
    }
  });
  return renombrado;
};

export const useLogosApp = () => obtenerLogosApp(useConfiguracionApp());
