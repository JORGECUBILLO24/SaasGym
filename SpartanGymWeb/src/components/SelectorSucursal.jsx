import { useEffect, useId, useState } from 'react';
import { Building2 } from 'lucide-react';
import { sucursalesApi } from '../services/api';
import { useSucursalGlobal } from '../context/SucursalContext';

/**
 * Sucursal que filtra el inicio y los reportes. Solo cambia lo que se ve en este navegador. Con una
 * sola sucursal no hay nada que elegir y no aparece.
 */
const SelectorSucursal = ({ className = '' }) => {
  const { sucursalActivaId, setSucursalActivaId } = useSucursalGlobal();
  const [sucursales, setSucursales] = useState(null);
  const [error, setError] = useState(false);
  const id = useId();

  useEffect(() => {
    let vigente = true;
    sucursalesApi.listar()
      .then((lista) => { if (vigente) setSucursales(Array.isArray(lista) ? lista : []); })
      .catch(() => { if (vigente) setError(true); });
    return () => { vigente = false; };
  }, []);

  if (!sucursalActivaId && !(sucursales?.length > 1)) return null;
  const fueraDeLaLista = sucursalActivaId && !sucursales?.some((sucursal) => String(sucursal.id) === sucursalActivaId);

  return (
    <div className={`min-w-0 items-center gap-2 ${className}`}>
      <Building2 size={18} className="shrink-0 text-gray-400" aria-hidden="true" />
      <label htmlFor={id} className="sr-only">Sucursal que se muestra</label>
      <select
        id={id}
        value={sucursalActivaId}
        onChange={(evento) => setSucursalActivaId(evento.target.value)}
        className="campo-sistema select-legible min-h-11 w-full min-w-0 rounded-xl border border-white/10 bg-[#111] px-3 text-sm font-bold text-white outline-none transition-colors focus:border-red-600 md:max-w-60"
      >
        <option value="">Todas las sucursales</option>
        {fueraDeLaLista && (
          <option value={sucursalActivaId}>
            {sucursales && !error ? 'La sucursal elegida ya no está en la lista' : 'La sucursal elegida antes'}
          </option>
        )}
        {sucursales?.map((sucursal) => <option key={sucursal.id} value={sucursal.id}>{sucursal.nombre}</option>)}
      </select>
    </div>
  );
};

export default SelectorSucursal;
