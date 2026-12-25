import { useCallback, useEffect, useRef, useState } from 'react';

/**
 * Una pantalla con una lista y diálogos que la cambian: pide los datos, abre y cierra los diálogos y, al
 * terminar uno, avisa y vuelve a pedir.
 *
 * @param pedirDatos función estable que devuelve la promesa con los datos
 */
export const useListaConDialogos = (pedirDatos) => {
  const [datos, setDatos] = useState(null);
  const [error, setError] = useState(false);
  const [aviso, setAviso] = useState('');
  const [abierto, setAbierto] = useState(null);
  const avisoRef = useRef(null);

  const pedir = useCallback(() => pedirDatos().then((lista) => { setDatos(lista); setError(false); }).catch(() => setError(true)), [pedirDatos]);
  useEffect(() => { void pedir(); }, [pedir]);
  // El botón que abrió el diálogo puede ya no existir: el foco pasa a lo que se hizo.
  useEffect(() => { if (aviso) avisoRef.current?.focus(); }, [aviso]);

  return {
    datos,
    error,
    aviso,
    avisoRef,
    abierto,
    pedir,
    abrir: (nombre, elemento) => { setAviso(''); setAbierto({ nombre, elemento }); },
    cerrar: (revisar) => {
      setAbierto(null);
      if (revisar) void pedir();
    },
    alTerminar: (mensaje) => {
      setAbierto(null);
      setAviso(mensaje);
      void pedir();
    },
  };
};
