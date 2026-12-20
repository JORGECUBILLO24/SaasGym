import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, AlertTriangle, CalendarClock, Flame, Gift, MessageSquare, Pencil, Percent, Save, Trash2 } from 'lucide-react';
import { rachasApi } from '../../../services/api';

const TIPOS = [
  { valor: 'DESCUENTO', etiqueta: 'Descuento', icono: Percent, ayuda: 'Un porcentaje menos en la mensualidad u otro cobro.' },
  { valor: 'PREMIO', etiqueta: 'Premio', icono: Gift, ayuda: 'Algo que se entrega en recepción: un batido, una toalla…' },
  { valor: 'MENSAJE', etiqueta: 'Reconocimiento', icono: MessageSquare, ayuda: 'Solo un mensaje de felicitación en la app.' },
];

const formularioInicial = { dias: '15', titulo: '', descripcion: '', tipo: 'DESCUENTO', porcentaje: '10', activa: true };

/** Niveles de la llama en la app: mismos cortes que el servidor (15 y 30 días). */
const nivelDe = (dias) => (dias >= 30 ? { nombre: 'Legendaria', clase: 'text-amber-300' }
  : dias >= 15 ? { nombre: 'Épica', clase: 'text-purple-300' } : { nombre: 'Encendida', clase: 'text-orange-300' });

/**
 * Recompensas por racha de asistencia. Son opcionales: si no hay ninguna, la app solo muestra
 * la llama. La racha la calcula el servidor con las entradas al gimnasio (QR o recepción).
 */
const Rachas = () => {
  const [form, setForm] = useState(formularioInicial);
  const [lista, setLista] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [guardando, setGuardando] = useState(false);
  const [cargando, setCargando] = useState(true);
  const [editandoId, setEditandoId] = useState(null);
  const [porEliminar, setPorEliminar] = useState(null);
  const formularioRef = useRef(null);

  const cargar = async () => setLista(await rachasApi.recompensas());

  useEffect(() => {
    Promise.resolve()
      .then(cargar)
      .catch(() => setMensaje({ tipo: 'error', texto: 'No se pudieron cargar las recompensas.' }))
      .finally(() => setCargando(false));
  }, []);

  const guardar = async (evento) => {
    evento.preventDefault();
    setGuardando(true);
    setMensaje(null);
    try {
      const dias = Number(form.dias);
      if (!Number.isInteger(dias) || dias < 1 || dias > 365) throw new Error('Los días de racha van de 1 a 365.');
      const datos = {
        dias,
        titulo: form.titulo.trim(),
        descripcion: form.descripcion.trim() || null,
        tipo: form.tipo,
        porcentaje: form.tipo === 'DESCUENTO' ? Number(form.porcentaje) : null,
        activa: form.activa,
      };
      if (editandoId) await rachasApi.actualizar(editandoId, datos);
      else await rachasApi.crear(datos);
      setForm(formularioInicial);
      setEditandoId(null);
      await cargar();
      setMensaje({ tipo: 'exito', texto: 'Recompensa guardada. Los socios la verán en Progreso de la app.' });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo guardar la recompensa.' });
    } finally {
      setGuardando(false);
    }
  };

  const editar = (r) => {
    setEditandoId(r.id);
    setForm({ dias: String(r.dias), titulo: r.titulo, descripcion: r.descripcion || '', tipo: r.tipo, porcentaje: String(r.porcentaje ?? 10), activa: r.activa });
    setMensaje(null);
    formularioRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  const eliminar = async () => {
    const r = porEliminar;
    setPorEliminar(null);
    try {
      await rachasApi.eliminar(r.id);
      await cargar();
      setMensaje({ tipo: 'exito', texto: `Recompensa de ${r.dias} días eliminada.` });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo eliminar la recompensa.' });
    }
  };

  const tipoActual = TIPOS.find((t) => t.valor === form.tipo) || TIPOS[0];

  return (
    <div className="workspace-page w-full text-white">
      {mensaje && (
        <div role="status" className={`flex items-center gap-2 rounded-xl border p-3 text-xs font-bold ${
          mensaje.tipo === 'exito' ? 'border-green-500/20 bg-green-500/10 text-green-400' : 'border-red-500/20 bg-red-500/10 text-red-400'
        }`}>
          <AlertCircle size={15} /> {mensaje.texto}
        </div>
      )}

      <div className="workspace-grid workspace-grid--split-wide">
        <form ref={formularioRef} onSubmit={guardar} className="tarjeta-sistema rounded-2xl border border-white/10 bg-[#0a0a0a] p-5 shadow-2xl sm:p-6 lg:p-8">
          <div className="mb-6">
            <p className="text-[10px] font-black uppercase tracking-[0.22em] text-red-400">Rachas · opcional</p>
            <h2 className="mt-1 text-xl font-black text-white">{editandoId ? 'Editar recompensa' : 'Nueva recompensa'}</h2>
            <p className="mt-2 text-sm leading-6 text-gray-400">
              Premia la constancia: la racha cuenta los días que el socio entra, se gana con una semana (7 días) de ir y se pierde con 3 faltas en un mismo mes. Los días que el gimnasio no abre (según su horario) no cuentan como falta. Si no defines ninguna recompensa, la app solo muestra la llama de la racha.
            </p>
          </div>

          <div className="space-y-4">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <label className="block text-xs font-semibold text-gray-300">Días de racha
                <input required type="number" min="1" max="365" inputMode="numeric" value={form.dias}
                  className="campo-sistema mt-2 w-full rounded-xl border border-white/10 bg-[#151515] p-3 text-white outline-none"
                  onChange={(e) => setForm({ ...form, dias: e.target.value })} />
                <span className={`mt-1 block text-[11px] ${nivelDe(Number(form.dias) || 0).clase}`}>Llama {nivelDe(Number(form.dias) || 0).nombre} en la app</span>
              </label>
              {form.tipo === 'DESCUENTO' && (
                <label className="block text-xs font-semibold text-gray-300">Descuento (%)
                  <input required type="number" min="1" max="100" inputMode="numeric" value={form.porcentaje}
                    className="campo-sistema mt-2 w-full rounded-xl border border-white/10 bg-[#151515] p-3 text-white outline-none"
                    onChange={(e) => setForm({ ...form, porcentaje: e.target.value })} />
                </label>
              )}
            </div>

            <fieldset>
              <legend className="text-xs font-semibold text-gray-300">Tipo</legend>
              <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-3">
                {TIPOS.map(({ valor, etiqueta, icono: Icono }) => (
                  <button key={valor} type="button" aria-pressed={form.tipo === valor} onClick={() => setForm({ ...form, tipo: valor })}
                    className={`flex min-h-11 items-center justify-center gap-2 rounded-xl border px-3 text-sm font-bold transition-colors ${
                      form.tipo === valor ? 'border-red-500 bg-red-600/15 text-white' : 'border-white/10 text-gray-400 hover:bg-white/5'
                    }`}>
                    <Icono size={16} /> {etiqueta}
                  </button>
                ))}
              </div>
              <p className="mt-2 text-xs text-gray-500">{tipoActual.ayuda}</p>
            </fieldset>

            <label className="block text-xs font-semibold text-gray-300">Título que verá el socio
              <input required maxLength={80} placeholder="Ej. 10 % en tu mensualidad" value={form.titulo}
                className="campo-sistema mt-2 w-full rounded-xl border border-white/10 bg-[#151515] p-3 text-white outline-none"
                onChange={(e) => setForm({ ...form, titulo: e.target.value })} />
            </label>
            <label className="block text-xs font-semibold text-gray-300">Detalle (opcional)
              <textarea rows={2} maxLength={300} placeholder="Ej. Se aplica en tu próxima renovación. Reclámalo en recepción." value={form.descripcion}
                className="campo-sistema mt-2 w-full resize-y rounded-xl border border-white/10 bg-[#151515] p-3 text-white outline-none"
                onChange={(e) => setForm({ ...form, descripcion: e.target.value })} />
            </label>
            <label className="flex items-center gap-3 text-sm text-gray-300">
              <input type="checkbox" checked={form.activa} onChange={(e) => setForm({ ...form, activa: e.target.checked })} className="size-4 accent-red-600" />
              Activa (los socios la ven en la app)
            </label>
          </div>

          <div className="mt-6 flex gap-3">
            {editandoId && <button type="button" onClick={() => { setEditandoId(null); setForm(formularioInicial); }} className="min-h-11 rounded-xl border border-white/15 px-4 text-sm text-gray-300">Cancelar</button>}
            <button disabled={guardando} type="submit" className="boton-primario flex min-h-11 flex-1 items-center justify-center gap-2 rounded-xl bg-red-600 px-4 font-bold text-white hover:bg-red-700 disabled:cursor-wait disabled:opacity-60">
              <Save size={18} /> {guardando ? 'Guardando…' : editandoId ? 'Guardar cambios' : 'Guardar recompensa'}
            </button>
          </div>
        </form>

        <section className="tarjeta-sistema rounded-2xl border border-white/10 bg-[#0a0a0a] p-5 shadow-2xl sm:p-6">
          <div className="mb-4 flex items-center justify-between gap-3">
            <div>
              <p className="text-[10px] font-black uppercase tracking-[0.22em] text-gray-500">Escalera de rachas</p>
              <h3 className="text-lg font-black text-white">Recompensas definidas</h3>
            </div>
            <span className="rounded-full bg-white/5 px-3 py-1 text-[10px] font-black text-gray-400">{lista.filter((r) => r.activa).length} activas</span>
          </div>

          <ol className="space-y-3">
            {lista.map((r) => {
              const nivel = nivelDe(r.dias);
              const Icono = (TIPOS.find((t) => t.valor === r.tipo) || TIPOS[0]).icono;
              return (
                <li key={r.id} className={`flex items-center gap-3 rounded-xl border border-white/10 bg-white/[0.03] p-3 ${r.activa ? '' : 'opacity-50'}`}>
                  <div className="flex size-14 shrink-0 flex-col items-center justify-center rounded-xl border border-white/10 bg-[#151515]">
                    <Flame size={16} className={nivel.clase} />
                    <span className="text-lg font-black leading-none">{r.dias}</span>
                  </div>
                  <div className="min-w-0 flex-1">
                    <p className="flex items-center gap-1.5 truncate text-sm font-bold text-white"><Icono size={14} className="text-red-400" /> {r.titulo}</p>
                    <p className="truncate text-xs text-gray-400">
                      {r.dias} días de racha · Llama {nivel.nombre}{r.tipo === 'DESCUENTO' ? ` · ${r.porcentaje} %` : ''}{r.activa ? '' : ' · Inactiva'}
                    </p>
                  </div>
                  <button type="button" onClick={() => editar(r)} aria-label={`Editar recompensa de ${r.dias} días`} className="flex size-11 shrink-0 items-center justify-center rounded-xl border border-white/15 text-gray-300 hover:bg-white/10 hover:text-white"><Pencil size={17} /></button>
                  <button type="button" onClick={() => setPorEliminar(r)} aria-label={`Eliminar recompensa de ${r.dias} días`} className="flex size-11 shrink-0 items-center justify-center rounded-xl border border-red-500/30 text-red-400 hover:bg-red-600 hover:text-white"><Trash2 size={17} /></button>
                </li>
              );
            })}
          </ol>
          {cargando && lista.length === 0 && <p role="status" className="rounded-xl border border-dashed border-white/10 p-6 text-center text-sm text-gray-400">Cargando recompensas…</p>}
          {!cargando && lista.length === 0 && (
            <p className="rounded-xl border border-dashed border-white/10 bg-white/[0.02] p-6 text-center text-sm text-gray-400">
              {mensaje?.tipo === 'error' ? 'No se pudieron cargar las recompensas.' : 'Sin recompensas: la app muestra solo la llama de la racha.'}
            </p>
          )}
        </section>
      </div>

      <section className="tarjeta-sistema flex flex-col gap-3 rounded-2xl border border-white/10 bg-[#0a0a0a] p-5 shadow-2xl sm:flex-row sm:items-center sm:justify-between sm:p-6">
        <div className="flex items-start gap-3">
          <CalendarClock size={20} className="mt-0.5 shrink-0 text-red-400" aria-hidden="true" />
          <div>
            <h3 className="text-base font-black text-white">Días que el gimnasio no abre</h3>
            <p className="mt-1 text-sm text-gray-400">
              Los días fuera del horario y los que marques cerrados en el calendario no cuentan como falta para la racha.
            </p>
          </div>
        </div>
        <Link to="/admin/horario" className="inline-flex min-h-11 shrink-0 items-center justify-center rounded-xl border border-white/15 px-4 text-sm font-bold text-gray-200 hover:bg-white/10">
          Abrir horario
        </Link>
      </section>

      {porEliminar && (
        <div role="dialog" aria-modal="true" aria-labelledby="titulo-eliminar-racha" className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4">
          <div className="w-full max-w-sm rounded-2xl border border-red-500/30 bg-[#0a0a0a] p-6 shadow-2xl">
            <div className="flex items-center gap-2 text-red-400"><AlertTriangle size={20} /><h3 id="titulo-eliminar-racha" className="text-lg font-black">Eliminar recompensa</h3></div>
            <p className="mt-3 text-sm text-gray-300">
              «{porEliminar.titulo}» ({porEliminar.dias} días) dejará de verse en la app. Si solo quieres pausarla, mejor desactívala.
            </p>
            <div className="mt-6 flex gap-3">
              <button type="button" onClick={() => setPorEliminar(null)} className="min-h-11 flex-1 rounded-xl border border-white/15 text-sm text-gray-300">Cancelar</button>
              <button type="button" onClick={eliminar} className="min-h-11 flex-1 rounded-xl bg-red-600 text-sm font-bold text-white hover:bg-red-700">Eliminar</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default Rachas;
