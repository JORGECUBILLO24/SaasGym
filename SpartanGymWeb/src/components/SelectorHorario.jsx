import { Clock } from 'lucide-react';
import { DIAS_SEMANA, LUNES_A_VIERNES, TODOS_LOS_DIAS, ordenarDias, partesHora, unirHora } from '../utils/horario';

// Selectores para el horario de una sucursal: la hora se arma eligiendo hora, minutos y AM/PM, y
// los días se marcan con botones. Nadie escribe la hora ni los días a mano.

const HORAS = Array.from({ length: 12 }, (_, i) => i + 1);
const MINUTOS = ['00', '15', '30', '45'];

const claseSelect = 'w-full cursor-pointer rounded-xl border border-white/5 bg-[#111] px-3 py-3 text-white outline-none transition-all focus:border-red-600';

export const SelectorHora = ({ id, etiqueta, value, onChange }) => {
  const partes = partesHora(value);
  const cambiar = (cambio) => onChange(unirHora({ ...partes, ...cambio }));
  return (
    <fieldset>
      <legend className="mb-2 flex items-center gap-1.5 text-xs font-bold uppercase text-gray-500">
        <Clock size={13} aria-hidden="true" /> {etiqueta}
      </legend>
      <div className="flex items-center gap-2">
        <select id={`${id}-hora`} aria-label={`${etiqueta}: hora`} value={partes.hora}
          onChange={(e) => cambiar({ hora: Number(e.target.value) })} className={claseSelect}>
          {HORAS.map((h) => <option key={h} value={h}>{String(h).padStart(2, '0')}</option>)}
        </select>
        <span className="font-black text-gray-500" aria-hidden="true">:</span>
        <select id={`${id}-minuto`} aria-label={`${etiqueta}: minutos`} value={MINUTOS.includes(partes.minuto) ? partes.minuto : '00'}
          onChange={(e) => cambiar({ minuto: e.target.value })} className={claseSelect}>
          {MINUTOS.map((m) => <option key={m} value={m}>{m}</option>)}
        </select>
        <div role="group" aria-label={`${etiqueta}: AM o PM`} className="flex shrink-0 overflow-hidden rounded-xl border border-white/10">
          {['AM', 'PM'].map((periodo) => (
            <button key={periodo} type="button" aria-pressed={partes.periodo === periodo}
              onClick={() => cambiar({ periodo })}
              className={`px-3 py-3 text-xs font-black transition-colors ${partes.periodo === periodo ? 'bg-red-600 text-white' : 'bg-[#111] text-gray-400 hover:bg-white/10'}`}>
              {periodo}
            </button>
          ))}
        </div>
      </div>
    </fieldset>
  );
};

export const SelectorDias = ({ etiqueta = 'Días que abre', value, onChange, error }) => {
  const elegidos = ordenarDias(value);
  const alternar = (codigo) => onChange(ordenarDias(
    elegidos.includes(codigo) ? elegidos.filter((d) => d !== codigo) : [...elegidos, codigo],
  ));
  const atajo = 'rounded-lg border border-white/10 px-2.5 py-1 text-[11px] font-bold text-gray-400 transition-colors hover:bg-white/10 hover:text-white';
  return (
    <fieldset>
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <legend className="text-xs font-bold uppercase text-gray-500">{etiqueta}</legend>
        <div className="flex gap-1.5">
          <button type="button" className={atajo} onClick={() => onChange([...LUNES_A_VIERNES])}>Lun a vie</button>
          <button type="button" className={atajo} onClick={() => onChange([...TODOS_LOS_DIAS])}>Todos</button>
        </div>
      </div>
      <div className="grid grid-cols-7 gap-1.5">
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
      {error && <p role="alert" className="mt-2 text-xs font-bold text-red-400">{error}</p>}
    </fieldset>
  );
};
