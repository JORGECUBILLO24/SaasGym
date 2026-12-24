import { useEffect, useRef } from 'react';

/**
 * El aviso de un envío sale arriba de la pantalla y en el teléfono queda lejos del botón que se tocó:
 * se acerca. Si ya se ve, no mueve nada.
 */
export const useALaVista = (aviso) => {
  const ref = useRef(null);
  useEffect(() => {
    if (aviso) ref.current?.scrollIntoView?.({ block: 'nearest' });
  }, [aviso]);
  return ref;
};
