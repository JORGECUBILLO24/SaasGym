import { createContext, useContext, useEffect, useState } from 'react';
import { suscripcionApi } from '../services/api';

const ModulosContext = createContext(null);

/**
 * Las partes que incluye el plan del gimnasio, para no enseñar las demás. Mientras no se sabe, o si no
 * se pudo saber, se enseña todo: quien de verdad lo impide es la API.
 */
export const ModulosProvider = ({ children }) => {
  const [modulos, setModulos] = useState(null);

  useEffect(() => {
    let vigente = true;
    suscripcionApi.modulos()
      .then((datos) => { if (vigente) setModulos(datos?.modulos || null); })
      .catch(() => { /* se queda enseñando todo */ });
    return () => { vigente = false; };
  }, []);

  return <ModulosContext.Provider value={modulos}>{children}</ModulosContext.Provider>;
};

/** incluye('TIENDA'): si el plan trae esa parte. */
export const useIncluye = () => {
  const modulos = useContext(ModulosContext);
  return (modulo) => !modulo || !modulos || modulos.includes(modulo);
};
