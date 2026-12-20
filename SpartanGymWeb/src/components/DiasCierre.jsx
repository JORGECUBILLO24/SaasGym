import { useEffect, useState } from 'react';
import { CalendarOff, Plus, Trash2 } from 'lucide-react';
import { rachasApi } from '../services/api';

const formatoFecha = new Intl.DateTimeFormat('es-NI', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });

// «2026-12-25» se lee como fecha local (sin desplazarla por la zona horaria).
const fechaLarga = (iso) => {
  const [anio, mes, dia] = String(iso).slice(0, 10).split('-').map(Number);
  if (!anio || !mes || !dia) return String(iso ?? '—');
  const texto = formatoFecha.format(new Date(anio, mes - 1, dia));
  // Solo la primera letra en mayúscula: «Viernes, 25 de diciembre de 2026».
  return texto.charAt(0).toUpperCase() + texto.slice(1);
};

/**
 * Días en que el gimnasio cierra (feriados, mantenimiento...). El admin los elige con el cuadro
 * de fecha; esos días no cuentan como falta para la racha de nadie.
 */
const DiasCierre = () => {
  const [dias, setDias] = useState([]);
  const [fecha, setFecha] = useState('');
  const [motivo, setMotivo] = useState('');
  const [mensaje, setMensaje] = useState(null);
  const [guardando, setGuardando] = useState(false);

  const cargar = async () => setDias(await rachasApi.diasCierre());

  useEffect(() => {
    Promise.resolve()
      .then(cargar)
      .catch(() => setMensaje({ tipo: 'error', texto: 'No se pudieron cargar los días cerrados.' }));
  }, []);

  const agregar = async (evento) => {
    evento.preventDefault();
    if (!fecha) return;
    setGuardando(true);
    setMensaje(null);
    try {
      await rachasApi.agregarDiaCierre({ fecha, motivo: motivo.trim() || null });
      setFecha('');
      setMotivo('');
      await cargar();
      setMensaje({ tipo: 'exito', texto: `El ${fechaLarga(fecha)} quedó como día cerrado.` });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo guardar el día cerrado.' });
    } finally {
      setGuardando(false);
    }
  };

  const quitar = async (dia) => {
    setMensaje(null);
    try {
      await rachasApi.quitarDiaCierre(dia.id);
      await cargar();
      setMensaje({ tipo: 'exito', texto: `El ${fechaLarga(dia.fecha)} vuelve a ser un día normal.` });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo quitar el día cerrado.' });
    }
  };

  return (
    <section aria-label="Días cerrados" className="tarjeta-sistema rounded-2xl border border-white/10 bg-[#0a0a0a] p-5 shadow-2xl sm:p-6">
      <div className="mb-4">
        <p className="text-[10px] font-black uppercase tracking-[0.22em] text-gray-500">Rachas</p>
        <h3 className="flex items-center gap-2 text-lg font-black text-white"><CalendarOff size={18} className="text-red-400" /> Días cerrados</h3>
        <p className="mt-1 text-sm text-gray-400">Los días que el gimnasio no abre no cuentan como falta para la racha.</p>
      </div>

      <form onSubmit={agregar} className="grid grid-cols-1 items-end gap-3 sm:grid-cols-[minmax(0,1fr)_minmax(0,1fr)_auto]">
        <label className="block text-xs font-semibold text-gray-300">Fecha
          <input required type="date" value={fecha} onChange={(e) => setFecha(e.target.value)}
            className="campo-sistema mt-2 w-full rounded-xl border border-white/10 bg-[#151515] p-3 text-white outline-none" />
        </label>
        <label className="block text-xs font-semibold text-gray-300">Motivo (opcional)
          <input maxLength={80} placeholder="Ej. Feriado nacional" value={motivo} onChange={(e) => setMotivo(e.target.value)}
            className="campo-sistema mt-2 w-full rounded-xl border border-white/10 bg-[#151515] p-3 text-white outline-none" />
        </label>
        <button type="submit" disabled={guardando || !fecha}
          className="boton-primario flex min-h-11 items-center justify-center gap-2 rounded-xl bg-red-600 px-4 font-bold text-white hover:bg-red-700 disabled:cursor-not-allowed disabled:opacity-60">
          <Plus size={18} /> {guardando ? 'Guardando…' : 'Marcar cerrado'}
        </button>
      </form>

      {mensaje && (
        <p role="status" className={`mt-3 text-xs font-bold ${mensaje.tipo === 'exito' ? 'text-green-400' : 'text-red-400'}`}>{mensaje.texto}</p>
      )}

      {dias.length > 0 ? (
        <ul className="mt-4 space-y-2">
          {dias.map((dia) => (
            <li key={dia.id} className="flex items-center gap-3 rounded-xl border border-white/10 bg-white/[0.03] p-3">
              <div className="min-w-0 flex-1">
                <p className="text-sm font-bold text-white">{fechaLarga(dia.fecha)}</p>
                {dia.motivo && <p className="truncate text-xs text-gray-400">{dia.motivo}</p>}
              </div>
              <button type="button" onClick={() => quitar(dia)} aria-label={`Quitar el cierre del ${fechaLarga(dia.fecha)}`}
                className="flex size-11 shrink-0 items-center justify-center rounded-xl border border-red-500/30 text-red-400 hover:bg-red-600 hover:text-white">
                <Trash2 size={17} />
              </button>
            </li>
          ))}
        </ul>
      ) : (
        <p className="mt-4 rounded-xl border border-dashed border-white/10 p-4 text-center text-sm text-gray-400">No hay días cerrados: todos los días cuentan.</p>
      )}
    </section>
  );
};

export default DiasCierre;
