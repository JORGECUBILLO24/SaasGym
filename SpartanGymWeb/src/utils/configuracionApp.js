import { useEffect, useState } from 'react';
import { guardarDatoLocal, leerDatoLocal } from './almacenamientoLocal';
import { aplicarPreferenciaTema, CLAVE_CONFIGURACION } from './tema';
import { authStorage, configuracionApi } from '../services/api';
import { NOMBRE_PRODUCTO } from './marcaProducto';

export const EVENTO_CONFIGURACION = 'saasGym.settingsChanged';

export const COLORES_APARIENCIA_DEFECTO = {
  accentColor: '#1f5cb8',
  accentHoverColor: '#174a97',
  accentSoftColor: '#0b2347',
};

export const MONEDAS_DISPONIBLES = [
  { codigo: 'NIO', nombre: 'Córdobas', simbolo: 'C$', locale: 'es-NI' },
  { codigo: 'USD', nombre: 'Dólares', simbolo: 'US$', locale: 'en-US' },
];

export const CONFIGURACION_DEFECTO = {
  gymName: NOMBRE_PRODUCTO,
  email: '',
  phone: '',
  currency: 'NIO',
  taxRate: '15',
  theme: 'system',
  themeSource: 'system',
  ...COLORES_APARIENCIA_DEFECTO,
  appName: '',
  appLogo: '',
  appLogoNombre: '',
  logoPrincipal: '',
  logoPrincipalNombre: '',
  logoAcceso: '',
  logoAccesoNombre: '',
  fondoLogin: '',
};

const hexAEntero = (hex) => Number.parseInt(hex, 16);

const normalizarHex = (valor, respaldo = COLORES_APARIENCIA_DEFECTO.accentColor) => {
  const texto = String(valor || '').trim();
  const hex = texto.startsWith('#') ? texto.slice(1) : texto;

  return /^[0-9a-fA-F]{6}$/.test(hex) ? `#${hex.toLowerCase()}` : respaldo;
};

const hexARgb = (valor) => {
  const hex = normalizarHex(valor).slice(1);

  return {
    r: hexAEntero(hex.slice(0, 2)),
    g: hexAEntero(hex.slice(2, 4)),
    b: hexAEntero(hex.slice(4, 6)),
  };
};

const rgbAHex = ({ r, g, b }) =>
  `#${[r, g, b]
    .map((canal) => Math.max(0, Math.min(255, Math.round(canal))).toString(16).padStart(2, '0'))
    .join('')}`;

const mezclarColor = (color, destino, pesoDestino) => {
  const base = hexARgb(color);
  const final = hexARgb(destino);
  const pesoBase = 1 - pesoDestino;

  return rgbAHex({
    r: base.r * pesoBase + final.r * pesoDestino,
    g: base.g * pesoBase + final.g * pesoDestino,
    b: base.b * pesoBase + final.b * pesoDestino,
  });
};

/** Blanco si se lee sobre el color (4.5:1); si no, negro. */
export const textoSobre = (hex) => {
  const [r, g, b] = [1, 3, 5]
    .map((i) => Number.parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 1.05 / (0.2126 * r + 0.7152 * g + 0.0722 * b + 0.05) >= 4.5 ? '#ffffff' : '#000000';
};

export const crearPaletaApariencia = (configuracion = {}) => {
  const accentColor = normalizarHex(configuracion.accentColor);
  const accentHoverColor = normalizarHex(
    configuracion.accentHoverColor,
    mezclarColor(accentColor, '#000000', 0.18)
  );
  const accentSoftColor = normalizarHex(
    configuracion.accentSoftColor,
    mezclarColor(accentColor, '#000000', 0.62)
  );
  const { r, g, b } = hexARgb(accentColor);

  return {
    accentColor,
    accentHoverColor,
    accentSoftColor,
    accentRgb: `${r}, ${g}, ${b}`,
  };
};

export const leerConfiguracionApp = () => ({
  ...CONFIGURACION_DEFECTO,
  ...leerDatoLocal(CLAVE_CONFIGURACION, {}),
});

export const obtenerNombreGimnasio = (configuracion = {}) => {
  const nombre = String(configuracion.gymName || '').trim();
  return nombre || CONFIGURACION_DEFECTO.gymName;
};

export const guardarConfiguracionApp = (configuracion) => {
  const configuracionGuardada = guardarDatoLocal(CLAVE_CONFIGURACION, {
    ...leerConfiguracionApp(),
    ...configuracion,
  });

  if (typeof window !== 'undefined') {
    window.dispatchEvent(new Event(EVENTO_CONFIGURACION));
  }

  return configuracionGuardada;
};

/**
 * Guarda la configuración que llega de la API en lugar de la que había. No se mezclan: en el
 * navegador puede quedar la de otro gimnasio, y lo que este no tenga definido (logo, fondo, nombre
 * de la app) no puede heredarse de aquel. Solo el tema se conserva, porque es de quien lo usa.
 */
export const reemplazarConfiguracionApp = (configuracion) => {
  const { theme, themeSource } = leerConfiguracionApp();
  const configuracionGuardada = guardarDatoLocal(CLAVE_CONFIGURACION, {
    ...CONFIGURACION_DEFECTO,
    theme,
    themeSource,
    ...configuracion,
  });

  if (typeof window !== 'undefined') {
    window.dispatchEvent(new Event(EVENTO_CONFIGURACION));
  }

  return configuracionGuardada;
};

export const obtenerMonedaActual = () => {
  const codigo = leerConfiguracionApp().currency;

  return MONEDAS_DISPONIBLES.find((moneda) => moneda.codigo === codigo) || MONEDAS_DISPONIBLES[0];
};

export const obtenerSimboloMoneda = () => obtenerMonedaActual().simbolo;

export const formatearMoneda = (valor, codigoMoneda) => {
  const codigo = String(codigoMoneda || obtenerMonedaActual().codigo).toUpperCase() === 'USD' ? 'USD' : 'NIO';
  const moneda = MONEDAS_DISPONIBLES.find((item) => item.codigo === codigo) || MONEDAS_DISPONIBLES[0];
  const numero = Number(valor);
  const seguro = Number.isFinite(numero) ? numero : 0;
  const miles = new Intl.NumberFormat('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Math.abs(seguro));
  // «- US$ 165.00»: el signo va delante del símbolo. Lo que redondea a cero no lo lleva.
  const signo = seguro < 0 && /[1-9]/.test(miles) ? '- ' : '';
  return `${signo}${moneda.simbolo} ${miles}`;
};

export const obtenerMontoNumerico = (monto) => {
  if (typeof monto === 'number') return Number.isFinite(monto) ? monto : 0;

  const limpio = String(monto ?? '').trim().replace(/[^0-9,.-]/g, '');
  if (!limpio) return 0;

  const ultimaComa = limpio.lastIndexOf(',');
  const ultimoPunto = limpio.lastIndexOf('.');
  let normalizado = limpio;

  if (ultimaComa > -1 && ultimoPunto > -1) {
    normalizado = ultimaComa > ultimoPunto
      ? limpio.replace(/\./g, '').replace(',', '.')
      : limpio.replace(/,/g, '');
  } else if (ultimaComa > -1) {
    const decimales = limpio.length - ultimaComa - 1;
    normalizado = decimales > 0 && decimales <= 2
      ? limpio.replace(',', '.')
      : limpio.replace(/,/g, '');
  } else if (ultimoPunto > -1) {
    const decimales = limpio.length - ultimoPunto - 1;
    normalizado = decimales > 2 ? limpio.replace(/\./g, '') : limpio;
  }

  const numero = Number(normalizado);

  return Number.isFinite(numero) ? numero : 0;
};

const PATRON_MONTO_DOLAR_BASE = /(^|[^A-Za-z])\$([0-9][0-9,]*(?:\.[0-9]{1,2})?)/g;

export const convertirTextoMoneda = (texto) =>
  String(texto ?? '').replace(PATRON_MONTO_DOLAR_BASE, (_, prefijo, valor) =>
    `${prefijo}${formatearMoneda(Number(valor.replaceAll(',', '')))}`
  );

export const aplicarApariencia = (configuracion = leerConfiguracionApp()) => {
  if (typeof document === 'undefined') return crearPaletaApariencia(configuracion);

  const paleta = crearPaletaApariencia(configuracion);
  const raiz = document.documentElement;

  raiz.style.setProperty('--accent-color', paleta.accentColor);
  raiz.style.setProperty('--accent-hover-color', paleta.accentHoverColor);
  raiz.style.setProperty('--accent-soft-color', paleta.accentSoftColor);
  raiz.style.setProperty('--accent-rgb', paleta.accentRgb);
  raiz.style.setProperty('--accent-sobre', textoSobre(paleta.accentColor));
  raiz.style.setProperty('--accent-sobre-hover', textoSobre(paleta.accentHoverColor));

  return paleta;
};

/** Trae la marca del gimnasio guardado en este navegador, o la del `slug` que se pida. */
export const sincronizarConfiguracionRemota = async (slug = '') => {
  // Sin gimnasio conocido no hay marca que pedir: se queda la del producto.
  if (!slug && !authStorage.getGymSlugConocido() && !authStorage.haySesion()) return leerConfiguracionApp();
  try {
    const configuracionRemota = await (slug ? configuracionApi.obtenerDe(slug) : configuracionApi.obtener());

    if (!configuracionRemota || typeof configuracionRemota !== 'object') {
      return leerConfiguracionApp();
    }

    const configuracion = reemplazarConfiguracionApp(configuracionRemota);
    aplicarPreferenciaTema(configuracion.theme);
    aplicarApariencia(configuracion);
    return configuracion;
  } catch {
    return leerConfiguracionApp();
  }
};

export const useConfiguracionApp = () => {
  const [configuracion, setConfiguracion] = useState(leerConfiguracionApp);

  useEffect(() => {
    const actualizar = () => setConfiguracion(leerConfiguracionApp());

    window.addEventListener('storage', actualizar);
    window.addEventListener(EVENTO_CONFIGURACION, actualizar);

    return () => {
      window.removeEventListener('storage', actualizar);
      window.removeEventListener(EVENTO_CONFIGURACION, actualizar);
    };
  }, []);

  return configuracion;
};
