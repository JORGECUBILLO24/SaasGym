import { useCallback, useEffect, useState } from 'react';
import { configuracionApi } from '../services/api';
import { CONFIGURACION_DEFECTO, crearPaletaApariencia, textoSobre } from './configuracionApp';
import { ESPERA_MAXIMA_MS, INTERVALO_REINTENTO_MS, esErrorDeArranque } from './despertarApi';

export { textoSobre };

/** Las variables del acento para una página de un gimnasio, sin tocar las del documento. */
export const estiloDeMarca = (configuracion) => {
  const paleta = crearPaletaApariencia(configuracion);
  return {
    '--accent-color': paleta.accentColor,
    '--accent-hover-color': paleta.accentHoverColor,
    '--accent-soft-color': paleta.accentSoftColor,
    '--accent-rgb': paleta.accentRgb,
    '--accent-sobre': textoSobre(paleta.accentColor),
    '--accent-sobre-hover': textoSobre(paleta.accentHoverColor),
  };
};

/**
 * La marca pública de un gimnasio por su slug. Queda solo en la página que la pide: no se guarda en
 * el navegador, para que mirar la página de un gimnasio no cambie el panel de otro ni a dónde entra.
 *
 * estado: 'cargando' | 'activando' (el servidor está arrancando y se reintenta) | 'lista' |
 * 'no-existe' | 'no-disponible' (suspendido) | 'error'.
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
        const estado = error?.status === 403 ? 'no-disponible'
          : error?.status === 404 || error?.status === 400 ? 'no-existe' : arrancando ? 'activando' : 'error';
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
