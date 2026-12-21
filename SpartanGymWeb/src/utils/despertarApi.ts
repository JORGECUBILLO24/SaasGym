import { useCallback, useEffect, useState } from 'react';

/**
 * Despierta la API de Render (plan gratis: se duerme y tarda ~3,5 min en arrancar).
 *
 * El rewrite de Vercel corta la espera antes de que arranque, así que desde Login y Registro se
 * llama DIRECTO a la API (sin pasar por /api) con un GET a /api/salud, que no necesita sesión ni
 * gimnasio ni base de datos. La URL sale de VITE_API_DIRECTA_URL (por ejemplo
 * https://spartangym-api.onrender.com); sin ella no se hace nada (desarrollo y pruebas).
 * Requiere que el origen del web esté en APP_CORS_ORIGINS de la API.
 */

export const MENSAJE_ACTIVANDO = 'El servidor se está activando, puede tardar hasta 4 minutos';
export const INTERVALO_REINTENTO_MS = 10_000;
export const ESPERA_MAXIMA_MS = 5 * 60_000;
const ESPERA_POR_INTENTO_MS = 10_000;

let despierta = false;

/** Solo para pruebas. */
export function reiniciarEstadoDespertar(): void {
  despierta = false;
}

const urlDirecta = (): string => String(import.meta.env.VITE_API_DIRECTA_URL ?? '').trim().replace(/\/+$/, '');

/** Un error de red o un 502/503/504 del reenvío significa "la API todavía está arrancando". */
export function esErrorDeArranque(err: unknown): boolean {
  const status = (err as { status?: number } | null)?.status;
  return !status || status === 502 || status === 503 || status === 504;
}

/** Vuelve a pedir las imágenes que fallaron mientras la API dormía. */
export function recargarImagenesRotas(): void {
  document.querySelectorAll('img').forEach((img) => {
    if (img.getAttribute('src') && img.complete && img.naturalWidth === 0) {
      const origen = img.src;
      img.src = origen;
    }
  });
}

async function responde(base: string): Promise<boolean> {
  const control = new AbortController();
  const corte = window.setTimeout(() => control.abort(), ESPERA_POR_INTENTO_MS);
  try {
    const respuesta = await fetch(`${base}/api/salud`, { cache: 'no-store', signal: control.signal });
    return respuesta.ok;
  } catch {
    return false;
  } finally {
    window.clearTimeout(corte);
  }
}

const pausa = (ms: number) => new Promise<void>((resolver) => window.setTimeout(resolver, ms));

/**
 * Reintenta cada 10 s hasta 5 minutos. Devuelve true si la API respondió; false si se acabó el
 * tiempo (entonces se deja intentar de todos modos).
 */
export async function esperarApi(base: string, cancelado: () => boolean): Promise<boolean> {
  const limite = Date.now() + ESPERA_MAXIMA_MS;
  while (!cancelado()) {
    if (await responde(base)) return true;
    if (Date.now() + INTERVALO_REINTENTO_MS > limite) return false;
    await pausa(INTERVALO_REINTENTO_MS);
  }
  return false;
}

/**
 * `activando` es true mientras la API no responde: la pantalla muestra el aviso y deja el botón en
 * espera. `reintentar()` vuelve a esperar (para cuando un login falla por el arranque).
 * `disponible` es false cuando no hay VITE_API_DIRECTA_URL: entonces no hay nada que esperar.
 */
export function useDespertarApi(): { activando: boolean; reintentar: () => void; disponible: boolean } {
  const base = urlDirecta();
  const [activando, setActivando] = useState(Boolean(base) && !despierta);
  const [ronda, setRonda] = useState(0);

  useEffect(() => {
    if (!base || (despierta && ronda === 0)) return undefined;
    let cancelado = false;
    esperarApi(base, () => cancelado).then((ok) => {
      if (cancelado) return;
      despierta = true;
      setActivando(false);
      if (ok) recargarImagenesRotas();
    });
    return () => {
      cancelado = true;
    };
  }, [base, ronda]);

  const reintentar = useCallback(() => {
    if (!base) return;
    despierta = false;
    setActivando(true);
    setRonda((n) => n + 1);
  }, [base]);

  return { activando, reintentar, disponible: Boolean(base) };
}
