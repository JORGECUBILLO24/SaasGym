import { useEffect, useRef } from 'react';

const ENFOCABLES = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Foco de un diálogo: al abrir entra en `[data-foco-inicial]` (o en lo primero que se pueda enfocar),
 * Tab no sale, Escape llama a `onEscape` y al cerrar vuelve a lo que estaba enfocado. Si eso ya no
 * existe (por ejemplo, la fila que se acaba de quitar), va al contenido de la página.
 */
export const useFocoDialogo = (onEscape) => {
  const dialogoRef = useRef(null);
  const escapeRef = useRef(onEscape);
  useEffect(() => { escapeRef.current = onEscape; }, [onEscape]);

  useEffect(() => {
    const dialogo = dialogoRef.current;
    const anterior = document.activeElement;
    const contenido = dialogo?.closest('main, [id^="contenido-"]');
    const enfocables = () => [...(dialogo?.querySelectorAll(ENFOCABLES) || [])];

    (dialogo?.querySelector('[data-foco-inicial]') || enfocables()[0])?.focus();

    const alPresionar = (evento) => {
      if (evento.key === 'Escape') {
        escapeRef.current?.();
        return;
      }
      if (evento.key !== 'Tab') return;
      const lista = enfocables();
      if (!lista.length) return;
      const primero = lista[0];
      const ultimo = lista[lista.length - 1];
      const actual = document.activeElement;
      const fuera = !dialogo.contains(actual);
      if (evento.shiftKey ? fuera || actual === primero : fuera || actual === ultimo) {
        evento.preventDefault();
        (evento.shiftKey ? ultimo : primero).focus();
      }
    };

    window.addEventListener('keydown', alPresionar);
    return () => {
      window.removeEventListener('keydown', alPresionar);
      anterior?.focus?.();
      if (document.activeElement !== anterior || !anterior?.isConnected) contenido?.focus({ preventScroll: true });
    };
  }, []);

  return dialogoRef;
};
