import { useCallback, useEffect, useState } from 'react';
import { configuracionApi } from '../services/api';
import { CONFIGURACION_DEFECTO, crearPaletaApariencia } from './configuracionApp';
import { ESPERA_MAXIMA_MS, INTERVALO_REINTENTO_MS, esErrorDeArranque } from './despertarApi';

/** Blanco si se lee sobre el color (4.5:1); si no, negro. */
export const textoSobre = (hex) => {
  const [r, g, b] = [1, 3, 5]
    .map((i) => Number.parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 1.05 / (0.2126 * r + 0.7152 * g + 0.0722 * b + 0.05) >= 4.5 ? '#ffffff' : '#000000';
};

/** Las variables del acento para una página de un gimnasio, sin tocar las del documento. */
export const estiloDeMarca = (configuracion) => {
  const paleta = crearPaletaApariencia(configuracion);
  return {
    '--accent-color': paleta.accentColor,
    '--accent-hover-color': paleta.accentHoverColor,
    '--accent-soft-color': paleta.accentSoftColor,
    '--accent-rgb': paleta.accentRgb,
    '--accent-sobre': textoSobre(paleta.accentColor),
  };
};

/**
 * La marca pública de un gimnasio por su slug. Queda solo en la página que la pide: no se guarda en
 * el navegador, para que mirar la página de un gimnasio no cambie el panel de otro ni a dónde entra.
 *
 * estado: 'cargando' | 'activando' (el servidor está arrancando y se reintenta) | 'lista' |
 * 'no-existe' | 'error'.
 */
export const useMarcaGimnasio = (slugPedido) => {
  const slug = String(slugPedido || '').trim().toLowerCase();
  const [resultado, setResultado] = useState({ slug: '', estado: 'cargando', configuracion: null });
  const [intento, setIntento] = useState(0);

  useEffect(() => {
    if (!slug) return undefined;
    let vigente = true;
    let espera;
    const limite = Date.now() + ESPERA_MAXIMA_MS;
    const pedir = async () => {
      try {
        const datos = await configuracionApi.obtenerDe(slug);
        if (vigente) setResultado({ slug, estado: 'lista', configuracion: { ...CONFIGURACION_DEFECTO, ...datos } });
      } catch (error) {
        if (!vigente) return;
        const arrancando = esErrorDeArranque(error) && Date.now() < limite;
        const estado = error?.status === 404 || error?.status === 400 ? 'no-existe' : arrancando ? 'activando' : 'error';
        setResultado({ slug, estado, configuracion: null });
        if (arrancando) espera = window.setTimeout(pedir, INTERVALO_REINTENTO_MS);
      }
    };
    void pedir();
    return () => {
      vigente = false;
      window.clearTimeout(espera);
    };
  }, [slug, intento]);

  const reintentar = useCallback(() => {
    setResultado({ slug: '', estado: 'cargando', configuracion: null });
    setIntento((n) => n + 1);
  }, []);

  // Al cambiar de slug, lo que hay es del gimnasio anterior: no se muestra mientras llega el nuevo.
  const actual = resultado.slug === slug ? resultado : { estado: slug ? 'cargando' : 'no-existe', configuracion: null };
  return { slug, estado: actual.estado, configuracion: actual.configuracion, reintentar };
};
