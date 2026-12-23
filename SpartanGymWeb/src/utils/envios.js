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
 */
export const crearEnvios = () => {
  const pendientes = new Map();
  return async (asunto, llamada) => {
    const clave = pendientes.get(asunto) ?? nuevaClave();
    pendientes.set(asunto, clave);
    try {
      const respuesta = await llamada(clave);
      pendientes.delete(asunto);
      return respuesta;
    } catch (error) {
      if (error?.codigo === 'ENVIO_REPETIDO_DISTINTO') pendientes.delete(asunto);
      throw error;
    }
  };
};

/** Las claves de una pantalla: duran lo que dura su formulario. */
export const useEnvios = () => useState(crearEnvios)[0];
