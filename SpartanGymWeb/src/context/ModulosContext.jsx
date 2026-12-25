import { createContext, useContext, useEffect, useState } from 'react';
import { fiscalApi, puestosApi, suscripcionApi } from '../services/api';

/** Para `puede`: lo que solo hace quien no tiene un puesto que lo limite. */
export const SIN_PUESTO = 'SIN_PUESTO';

const TODO = { modulos: null, permisos: null, puesto: null, listo: true, conFiscal: false };
const ModulosContext = createContext(TODO);

/**
 * Las partes que incluyen el plan del gimnasio y el puesto de la persona, para no enseñar las demás.
 * Mientras no se sabe, o si no se pudo saber, se enseña todo: quien de verdad lo impide es la API.
 */
export const ModulosProvider = ({ children }) => {
  const [valor, setValor] = useState({ ...TODO, listo: false });

  useEffect(() => {
    let vigente = true;
    const poner = (datos) => { if (vigente) setValor((actual) => ({ ...actual, ...datos })); };
    suscripcionApi.modulos().then((datos) => poner({ modulos: datos?.modulos || null })).catch(() => { /* se queda enseñando todo */ });
    puestosApi.mio()
      .then((mio) => poner({ permisos: mio?.todo === false ? mio.permisos : null, puesto: mio?.puesto || null, listo: true }))
      .catch(() => poner({ listo: true }));
    fiscalApi.activa().then((datos) => poner({ conFiscal: Boolean(datos?.activa) })).catch(() => { /* sin el botón de facturar */ });
    return () => { vigente = false; };
  }, []);

  return <ModulosContext.Provider value={valor}>{children}</ModulosContext.Provider>;
};

/** incluye('TIENDA'): si el plan trae esa parte. */
export const useIncluye = () => {
  const { modulos } = useContext(ModulosContext);
  return (modulo) => !modulo || !modulos || modulos.includes(modulo);
};

/**
 * puede('CAJA'): si el puesto deja hacerlo; con una lista, basta uno. `conFiscal`: si el gimnasio ya
 * factura con numeración autorizada.
 */
export const usePermisos = () => {
  const { permisos, puesto, listo, conFiscal } = useContext(ModulosContext);
  const puede = (permiso) => !permiso || !permisos || [permiso].flat().some((uno) => permisos.includes(uno));
  return { puede, puesto, listo, conFiscal };
};
