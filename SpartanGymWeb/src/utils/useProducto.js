import { useCallback, useEffect, useState } from 'react';
import { productoApi } from '../services/api';
import { CONTACTO_PRODUCTO } from './marcaProducto';

const VACIO = { contacto: CONTACTO_PRODUCTO, planes: [], politicaReembolso: null };

/**
 * Lo que la plataforma publicó del producto: contacto, planes y política de reembolso. Mientras llega, o
 * si no llega, la página se ve completa sin eso.
 *
 * @returns { contacto, planes, politicaReembolso, estado: 'cargando' | 'listo' | 'error', reintentar }
 */
export const useProducto = () => {
  const [producto, setProducto] = useState({ ...VACIO, estado: 'cargando' });

  const pedir = useCallback(() => productoApi.publico().then(
    ({ contacto, planes, politicaReembolso }) => setProducto({
      contacto: { correo: contacto?.correo || CONTACTO_PRODUCTO.correo, whatsapp: contacto?.whatsapp || CONTACTO_PRODUCTO.whatsapp },
      planes: planes || [],
      politicaReembolso: politicaReembolso || null,
      estado: 'listo',
    }),
    () => setProducto({ ...VACIO, estado: 'error' }),
  ), []);
  useEffect(() => { void pedir(); }, [pedir]);

  const reintentar = () => {
    setProducto({ ...VACIO, estado: 'cargando' });
    void pedir();
  };
  return { ...producto, reintentar };
};
