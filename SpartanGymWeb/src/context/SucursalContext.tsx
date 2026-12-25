import { createContext, useCallback, useContext, useState, type ReactNode } from 'react';

interface SucursalContextValue {
  /** Id de la sucursal elegida en el selector global, o '' si se ven todas. */
  sucursalActivaId: string;
  setSucursalActivaId: (id: string) => void;
}

const SucursalContext = createContext<SucursalContextValue | undefined>(undefined);

export const useSucursalGlobal = (): SucursalContextValue => {
  const context = useContext(SucursalContext);
  if (!context) {
    throw new Error('useSucursalGlobal debe usarse dentro de un SucursalProvider');
  }
  return context;
};

/** La sucursal elegida, o '' si se ven todas o la página no tiene selector (recepción). */
export const useSucursalElegida = (): string => useContext(SucursalContext)?.sucursalActivaId ?? '';

export const SucursalProvider = ({ children }: { children: ReactNode }) => {
  const [sucursalActivaId, setSucursal] = useState<string>(() => {
    return localStorage.getItem('global_sucursal_id') || '';
  });

  // Se guarda antes de pintar: la página se vuelve a pedir en ese mismo cambio, y api.ts lee la
  // sucursal de aquí.
  const setSucursalActivaId = useCallback((id: string) => {
    if (id) localStorage.setItem('global_sucursal_id', id);
    else localStorage.removeItem('global_sucursal_id');
    setSucursal(id);
  }, []);

  return (
    <SucursalContext.Provider value={{ sucursalActivaId, setSucursalActivaId }}>
      {children}
    </SucursalContext.Provider>
  );
};
