import { imagenApi } from '../services/api';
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
  if (!nombreGuardado) return nombreActual.toLowerCase() === 'saasgym';
  return String(nombreGuardado).trim().toLowerCase() === nombreActual.trim().toLowerCase();
};

export const obtenerLogosApp = (configuracion = {}) => {
  const nombre = obtenerNombreGimnasio(configuracion);
  const logoPrincipalValido = correspondeAlNombreActual(configuracion.logoPrincipal, configuracion.logoPrincipalNombre, nombre);
  const logoAccesoValido = correspondeAlNombreActual(configuracion.logoAcceso, configuracion.logoAccesoNombre, nombre);
  const esMarcaPredeterminada = nombre.toLowerCase() === 'saasgym';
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

export const useLogosApp = () => obtenerLogosApp(useConfiguracionApp());
