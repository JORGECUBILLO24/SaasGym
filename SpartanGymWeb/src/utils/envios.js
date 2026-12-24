import { useState } from 'react';

// crypto.randomUUID solo existe en https: sin él, hora y azar bastan para no repetirse.
const nuevaClave = () => globalThis.crypto?.randomUUID?.()
  ?? `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 14).padEnd(12, '0')}`;

/**
 * La Idempotency-Key de cada envío que crea dinero o rutinas: la misma en todos los reintentos, para
 * que la API no lo guarde dos veces, y una nueva cuando ya se guardó.
 *
 * El `asunto` separa lo que no es el mismo envío (cobrar a un socio y cobrar a otro). Con los mismos
 * asunto y clave pero otros datos, la API responde ENVIO_REPETIDO_DISTINTO: ahí sí se empieza de nuevo.
 *
 * La clave de un envío sin respuesta se guarda en la pestaña, por `pantalla`: recargar o volver más
 * tarde no puede convertir el reintento en un segundo cobro.
 */
export const crearEnvios = (pantalla) => {
  const memoria = new Map();
  const llave = (asunto) => `saasgym_envio:${pantalla}:${asunto}`;
  // Sin sessionStorage (navegación muy restringida) queda solo la memoria.
  const enPestana = (accion) => {
    try {
      return pantalla ? accion(globalThis.sessionStorage) : null;
    } catch {
      return null;
    }
  };
  const olvidar = (asunto) => {
    memoria.delete(asunto);
    enPestana((guardado) => guardado.removeItem(llave(asunto)));
  };
  return async (asunto, llamada) => {
    const clave = memoria.get(asunto) ?? enPestana((guardado) => guardado.getItem(llave(asunto))) ?? nuevaClave();
    memoria.set(asunto, clave);
    enPestana((guardado) => guardado.setItem(llave(asunto), clave));
    try {
      const respuesta = await llamada(clave);
      olvidar(asunto);
      return respuesta;
    } catch (error) {
      if (error?.codigo === 'ENVIO_REPETIDO_DISTINTO') olvidar(asunto);
      throw error;
    }
  };
};

/** Las claves de una pantalla. */
export const useEnvios = (pantalla) => useState(() => crearEnvios(pantalla))[0];
