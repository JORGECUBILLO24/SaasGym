import { DIAS_SEMANA, LUNES_A_VIERNES, TODOS_LOS_DIAS, ordenarDias } from '../utils/horario';

// Días de la semana que abre el gimnasio o una sucursal: se marcan con botones, nadie los escribe.
// La hora se elige con CampoHora (SelectorFechaHora.jsx), el reloj con AM/PM.

export const SelectorDias = ({ etiqueta = 'Días que abre', value, onChange, error }) => {
  const elegidos = ordenarDias(value);
  const alternar = (codigo) => onChange(ordenarDias(
    elegidos.includes(codigo) ? elegidos.filter((d) => d !== codigo) : [...elegidos, codigo],
  ));
  const atajo = 'rounded-lg border border-white/10 px-2.5 py-1 text-xs font-bold text-gray-400 transition-colors hover:bg-white/10 hover:text-white';
  return (
    <fieldset aria-label={etiqueta} aria-invalid={Boolean(error)}>
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <legend className="text-xs font-bold uppercase text-gray-500">{etiqueta}</legend>
        <div className="flex gap-1.5">
          <button type="button" className={atajo} onClick={() => onChange([...LUNES_A_VIERNES])}>Lun a vie</button>
          <button type="button" className={atajo} onClick={() => onChange(TODOS_LOS_DIAS.slice(0, 6))}>Lun a sáb</button>
          <button type="button" className={atajo} onClick={() => onChange([...TODOS_LOS_DIAS])}>Todos</button>
        </div>
      </div>
      <div className="campo-dias grid grid-cols-7 gap-1.5">
        {DIAS_SEMANA.map((dia) => {
          const activo = elegidos.includes(dia.codigo);
          return (
            <button key={dia.codigo} type="button" aria-pressed={activo} aria-label={dia.largo} title={dia.largo}
              onClick={() => alternar(dia.codigo)}
              className={`rounded-xl border py-2.5 text-xs font-black transition-colors ${activo ? 'border-red-600 bg-red-600 text-white' : 'border-white/10 bg-[#111] text-gray-400 hover:bg-white/10'}`}>
              {dia.corto}
            </button>
          );
        })}
      </div>
      {error && <p role="alert" className="mt-2 text-xs font-bold text-error">{error}</p>}
    </fieldset>
  );
};
