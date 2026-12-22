import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AlertCircle, CalendarCheck, CalendarDays, ChevronLeft, ChevronRight, StickyNote } from 'lucide-react';
import { horarioApi } from '../../../services/api';
import { SelectorDias } from '../../../components/SelectorHorario';
import { CampoHora, DialogoFechaHora } from '../../../components/SelectorFechaHora';
import {
  MESES_CORTOS, MESES_LARGOS, SEMANA_CALENDARIO, a12, abreSegunGeneral, fechaLarga, isoDesdeFecha, semanasDelMes, textoDias,
} from '../../../utils/horario';

// Horario del gimnasio, en tres pasos como lo pidió Jorge:
// 1. Horario general (uno solo): días de la semana y horas de apertura y cierre.
// 2. Ventana de meses: elige todos o los que quiera, y ahí se aplica.
// 3. Calendario ya armado: toca un día para ponerle una nota, otro horario o marcarlo cerrado.
// El socio ve todo esto en la app, y la racha no cuenta como falta un día en que no se abrió.

const mesClave = (anio, mes) => `${anio}-${String(mes + 1).padStart(2, '0')}`;
const hoy = new Date();

const Horario = () => {
  const [general, setGeneral] = useState(null);
  const [form, setForm] = useState({ dias: ['LU', 'MA', 'MI', 'JU', 'VI', 'SA'], apertura: '06:00', cierre: '21:00' });
  const [elegirMeses, setElegirMeses] = useState(false);
  const [mes, setMes] = useState({ anio: hoy.getFullYear(), mes: hoy.getMonth() });
  const [dias, setDias] = useState({});
  const [diaEditando, setDiaEditando] = useState(null);
  const [mensaje, setMensaje] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [elegirFecha, setElegirFecha] = useState(false);
  // Día elegido en el selector de fecha: se abre en cuanto llega el horario de su mes.
  const diaPendiente = useRef(null);

  const celdas = useMemo(() => semanasDelMes(mes.anio, mes.mes), [mes]);

  const cargar = useCallback(async () => {
    const respuesta = await horarioApi.consultar(isoDesdeFecha(celdas[0]), isoDesdeFecha(celdas[celdas.length - 1]));
    setGeneral(respuesta.general);
    const porFecha = Object.fromEntries(respuesta.dias.map((d) => [d.fecha, d]));
    setDias(porFecha);
    const pendiente = diaPendiente.current;
    if (pendiente && porFecha[pendiente]) {
      diaPendiente.current = null;
      setDiaEditando(porFecha[pendiente]);
    }
    return respuesta.general;
  }, [celdas]);

  /** Desde el selector de fecha: salta a ese mes y abre el día para editarlo. */
  const irAFecha = (iso) => {
    setElegirFecha(false);
    const [anio, m] = iso.split('-').map(Number);
    if (anio === mes.anio && m - 1 === mes.mes && dias[iso]) {
      setDiaEditando(dias[iso]);
    } else {
      diaPendiente.current = iso;
      setMes({ anio, mes: m - 1 });
    }
  };

  // La primera vez, el formulario toma el horario guardado.
  useEffect(() => {
    let vigente = true;
    Promise.resolve()
      .then(cargar)
      .then((g) => {
        if (vigente && g) setForm((actual) => (actual.cargado ? actual : { dias: g.diasSemana, apertura: g.apertura, cierre: g.cierre, cargado: true }));
      })
      .catch(() => vigente && setMensaje({ tipo: 'error', texto: 'No se pudo cargar el horario.' }))
      .finally(() => vigente && setCargando(false));
    return () => { vigente = false; };
  }, [cargar]);

  // La hora se marca al intentar guardar, no mientras se elige.
  const [intento, setIntento] = useState(false);
  const pedirMeses = () => {
    setIntento(true);
    setMensaje(null);
    if (!form.dias.length) return setMensaje({ tipo: 'error', texto: 'Elige al menos un día de la semana.' });
    if (form.cierre <= form.apertura) return setMensaje({ tipo: 'error', texto: 'La hora de cierre tiene que ser después de la de apertura.' });
    return setElegirMeses(true);
  };

  const aplicar = async (meses) => {
    setElegirMeses(false);
    try {
      await horarioApi.guardarGeneral({ diasSemana: form.dias, apertura: form.apertura, cierre: form.cierre, meses });
      await cargar();
      setMensaje({ tipo: 'exito', texto: `Horario aplicado en ${meses.length === 1 ? '1 mes' : `${meses.length} meses`}. Los socios ya lo ven en la app.` });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo guardar el horario.' });
    }
  };

  const guardarDia = async (fecha, datos) => {
    try {
      if (datos) await horarioApi.guardarDia(fecha, datos);
      else await horarioApi.quitarDia(fecha);
      setDiaEditando(null);
      await cargar();
      setMensaje({ tipo: 'exito', texto: `${fechaLarga(fecha)}: ${datos ? 'guardado' : 'vuelve al horario general'}.` });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo guardar el día.' });
    }
  };

  const moverMes = (paso) => setMes(({ anio, mes: m }) => {
    const nuevo = new Date(anio, m + paso, 1);
    return { anio: nuevo.getFullYear(), mes: nuevo.getMonth() };
  });

  return (
    <div className="workspace-page w-full text-white">
      {mensaje && (
        <div role="status" className={`flex items-center gap-2 rounded-xl border p-3 text-xs font-bold ${
          mensaje.tipo === 'exito' ? 'border-green-500/20 bg-green-500/10 text-green-400' : 'border-error/30 bg-error/10 text-error'}`}>
          <AlertCircle size={15} /> {mensaje.texto}
        </div>
      )}

      <section className="tarjeta-sistema rounded-2xl border border-white/10 bg-[#0a0a0a] p-5 shadow-2xl sm:p-6">
        <p className="text-xs font-black uppercase tracking-[0.22em] text-red-400">Paso 1</p>
        <h2 className="mt-1 text-xl font-black text-white">Horario general</h2>
        <p className="mt-2 text-sm text-gray-400">
          Un solo horario para el gimnasio. Elige los días que abre y las horas; luego eliges los meses en que se aplica.
          {general && <> Ahora: <strong className="text-white">{textoDias(general.diasSemana)}, {a12(general.apertura)} a {a12(general.cierre)}</strong>, en {general.meses.length === 1 ? '1 mes' : `${general.meses.length} meses`}.</>}
        </p>
        <div className="mt-5 space-y-5">
          <SelectorDias value={form.dias} onChange={(d) => setForm({ ...form, dias: d })}
            error={form.dias.length ? '' : 'Elige al menos un día.'} />
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <CampoHora id="horario-apertura" etiqueta="Hora de apertura" value={form.apertura} onChange={(h) => setForm({ ...form, apertura: h })} />
            <CampoHora id="horario-cierre" etiqueta="Hora de cierre" value={form.cierre} onChange={(h) => setForm({ ...form, cierre: h })} conError={intento && form.cierre <= form.apertura} />
          </div>
          <div className="flex justify-end">
            <button type="button" onClick={pedirMeses}
              className="boton-primario flex min-h-11 items-center gap-2 rounded-xl bg-red-600 px-6 font-bold text-white hover:bg-red-700">
              <CalendarCheck size={18} /> Elegir meses y aplicar
            </button>
          </div>
        </div>
      </section>

      <section className="tarjeta-sistema rounded-2xl border border-white/10 bg-[#0a0a0a] p-5 shadow-2xl sm:p-6">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-xs font-black uppercase tracking-[0.22em] text-red-400">Paso 3</p>
            <h2 className="mt-1 text-xl font-black text-white">Calendario</h2>
            <p className="mt-1 text-sm text-gray-400">Toca un día para ponerle una nota, otro horario o marcarlo cerrado.</p>
          </div>
          <div className="flex items-center gap-1">
            <button type="button" onClick={() => moverMes(-1)} aria-label="Mes anterior" className="flex size-10 items-center justify-center rounded-full hover:bg-white/10"><ChevronLeft size={20} /></button>
            <button type="button" onClick={() => setElegirFecha(true)} aria-haspopup="dialog"
              aria-label={`${MESES_LARGOS[mes.mes]} de ${mes.anio}: elegir fecha en el calendario`}
              className="inline-flex min-h-10 min-w-40 items-center justify-center gap-2 rounded-xl px-3 text-sm font-bold hover:bg-white/10" aria-live="polite">
              <CalendarDays size={16} aria-hidden="true" />
              {MESES_LARGOS[mes.mes].replace(/^./, (l) => l.toUpperCase())} de {mes.anio}
            </button>
            <button type="button" onClick={() => moverMes(1)} aria-label="Mes siguiente" className="flex size-10 items-center justify-center rounded-full hover:bg-white/10"><ChevronRight size={20} /></button>
          </div>
        </div>

        <div className="grid grid-cols-7 gap-1 text-center text-xs font-bold text-gray-500" aria-hidden="true">
          {SEMANA_CALENDARIO.map((d) => <span key={d.largo} title={d.largo} className="py-1">{d.corto}</span>)}
        </div>
        <div className="mt-1 grid grid-cols-7 gap-1">
          {celdas.map((fecha) => {
            const iso = isoDesdeFecha(fecha);
            const delMes = fecha.getMonth() === mes.mes;
            const dia = dias[iso];
            if (!delMes) return <span key={iso} aria-hidden="true" />;
            return (
              <button key={iso} type="button" onClick={() => dia && setDiaEditando(dia)} disabled={!dia}
                aria-label={`${fechaLarga(iso)}: ${descripcionDia(dia)}`}
                className={`relative flex min-h-16 flex-col items-start rounded-xl border p-1.5 text-left transition-colors sm:min-h-20 sm:p-2 ${claseDia(dia)} ${dia?.especial ? 'ring-1 ring-amber-400/70' : ''} ${iso === isoDesdeFecha(hoy) ? 'outline outline-1 outline-red-500' : ''}`}>
                <span className="text-xs font-black">{fecha.getDate()}</span>
                {dia?.estado === 'ABIERTO' && (
                  <span className="mt-auto hidden text-xs leading-tight text-gray-400 sm:block">{a12(dia.apertura)}<br />{a12(dia.cierre)}</span>
                )}
                {dia?.estado === 'CERRADO' && <span className="-mx-1 mt-auto text-xs font-bold tracking-tighter text-gray-300 sm:mx-0 sm:tracking-normal">Cerrado</span>}
                {dia?.nota && <StickyNote size={12} className="absolute right-1.5 top-1.5 text-amber-300" aria-hidden="true" />}
              </button>
            );
          })}
        </div>
        <p className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-gray-500">
          <span>Borde dorado: día especial</span>
          <span className="inline-flex items-center gap-1"><StickyNote size={11} className="text-amber-300" /> con nota</span>
          <span>Gris: mes sin horario</span>
        </p>
        {cargando && <p role="status" className="mt-3 text-sm text-gray-400">Cargando horario…</p>}
      </section>

      {elegirFecha && (
        <DialogoFechaHora modo="fecha" titulo="Ir a una fecha del calendario"
          fecha={hoy.getMonth() === mes.mes && hoy.getFullYear() === mes.anio ? isoDesdeFecha(hoy) : `${mesClave(mes.anio, mes.mes)}-01`}
          onCancelar={() => setElegirFecha(false)}
          onAceptar={({ fecha }) => irAFecha(fecha)} />
      )}
      {elegirMeses && (
        <DialogoMeses inicial={general?.meses} onCancelar={() => setElegirMeses(false)} onAplicar={aplicar} />
      )}
      {diaEditando && (
        <DialogoDia dia={diaEditando} general={general} onCancelar={() => setDiaEditando(null)} onGuardar={guardarDia} />
      )}
    </div>
  );
};

const descripcionDia = (dia) => {
  if (!dia) return 'sin datos';
  const base = dia.estado === 'ABIERTO' ? `abierto de ${a12(dia.apertura)} a ${a12(dia.cierre)}`
    : dia.estado === 'CERRADO' ? 'cerrado' : 'sin horario';
  return dia.nota ? `${base}. Nota: ${dia.nota}` : base;
};

const claseDia = (dia) => {
  if (!dia || dia.estado === 'SIN_HORARIO') return 'border-white/5 bg-white/[0.02] text-gray-500 hover:bg-white/[0.06]';
  if (dia.estado === 'CERRADO') return 'border-white/20 bg-white/[0.08] text-gray-300 hover:bg-white/[0.12]';
  return 'border-white/10 bg-white/[0.04] text-white hover:bg-white/10';
};

/** Paso 2: los meses en que rige el horario general. Todos los del año o los que elija. */
const DialogoMeses = ({ inicial, onCancelar, onAplicar }) => {
  const [anio, setAnio] = useState(hoy.getFullYear());
  const [elegidos, setElegidos] = useState(() => new Set(inicial?.length ? inicial : [mesClave(hoy.getFullYear(), hoy.getMonth())]));
  const delAnio = MESES_CORTOS.map((_, m) => mesClave(anio, m));
  const alternar = (clave) => setElegidos((actual) => {
    const nuevo = new Set(actual);
    if (nuevo.has(clave)) nuevo.delete(clave); else nuevo.add(clave);
    return nuevo;
  });
  const todos = delAnio.every((c) => elegidos.has(c));
  const marcarAnio = () => setElegidos((actual) => {
    const nuevo = new Set(actual);
    delAnio.forEach((c) => (todos ? nuevo.delete(c) : nuevo.add(c)));
    return nuevo;
  });

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4" onMouseDown={(e) => e.target === e.currentTarget && onCancelar()}>
      <div role="dialog" aria-modal="true" aria-labelledby="titulo-meses" className="w-full max-w-md rounded-2xl border border-white/10 bg-[#0a0a0a] p-6 shadow-2xl">
        <p className="text-xs font-black uppercase tracking-[0.22em] text-red-400">Paso 2</p>
        <h3 id="titulo-meses" className="mt-1 flex items-center gap-2 text-lg font-black text-white"><CalendarDays size={18} /> ¿En qué meses se aplica?</h3>
        <div className="mt-4 flex items-center justify-between">
          <button type="button" onClick={() => setAnio(anio - 1)} aria-label="Año anterior" className="flex size-10 items-center justify-center rounded-full hover:bg-white/10"><ChevronLeft size={20} /></button>
          <span className="text-base font-black">{anio}</span>
          <button type="button" onClick={() => setAnio(anio + 1)} aria-label="Año siguiente" className="flex size-10 items-center justify-center rounded-full hover:bg-white/10"><ChevronRight size={20} /></button>
        </div>
        <div className="mt-3 grid grid-cols-3 gap-2 sm:grid-cols-4">
          {delAnio.map((clave, m) => (
            <button key={clave} type="button" aria-pressed={elegidos.has(clave)} aria-label={`${MESES_LARGOS[m]} de ${anio}`}
              onClick={() => alternar(clave)}
              className={`rounded-xl border py-3 text-sm font-bold transition-colors ${elegidos.has(clave) ? 'border-red-600 bg-red-600 text-white' : 'border-white/10 bg-[#111] text-gray-300 hover:bg-white/10'}`}>
              {MESES_CORTOS[m]}
            </button>
          ))}
        </div>
        <button type="button" onClick={marcarAnio} className="mt-3 w-full rounded-xl border border-white/15 py-2.5 text-sm font-bold text-gray-200 hover:bg-white/10">
          {todos ? `Quitar todos los meses de ${anio}` : `Todos los meses de ${anio}`}
        </button>
        <p className="mt-3 text-xs text-gray-500">{elegidos.size === 0 ? 'Elige al menos un mes.' : `${elegidos.size} ${elegidos.size === 1 ? 'mes elegido' : 'meses elegidos'} en total.`}</p>
        <div className="mt-5 flex gap-3">
          <button type="button" onClick={onCancelar} className="min-h-11 flex-1 rounded-xl border border-white/15 text-sm text-gray-300">Cancelar</button>
          <button type="button" disabled={!elegidos.size} onClick={() => onAplicar([...elegidos].sort())}
            className="min-h-11 flex-1 rounded-xl bg-red-600 text-sm font-bold text-white hover:bg-red-700 disabled:opacity-50">Aplicar</button>
        </div>
      </div>
    </div>
  );
};

/** Un día del calendario: abierto o cerrado, horario especial opcional y una nota para los socios. */
const DialogoDia = ({ dia, general, onCancelar, onGuardar }) => {
  const abreNormalmente = abreSegunGeneral(general, dia.fecha);
  const [cerrado, setCerrado] = useState(dia.estado === 'CERRADO');
  const conHorasPropias = dia.especial && dia.estado === 'ABIERTO'
    && (!abreNormalmente || dia.apertura !== general?.apertura || dia.cierre !== general?.cierre);
  const [horarioEspecial, setHorarioEspecial] = useState(Boolean(conHorasPropias));
  // Abrir un día que el horario general no abre necesita sus propias horas.
  const elegirAbierto = () => {
    setCerrado(false);
    if (!abreNormalmente) setHorarioEspecial(true);
  };
  const [apertura, setApertura] = useState(dia.apertura || general?.apertura || '06:00');
  const [cierre, setCierre] = useState(dia.cierre || general?.cierre || '21:00');
  const [nota, setNota] = useState(dia.nota || '');
  const [error, setError] = useState('');

  const guardar = () => {
    const notaLimpia = nota.trim();
    if (!cerrado && !horarioEspecial && !abreNormalmente) {
      return setError('Ese día no abre según el horario general: ponle un horario especial.');
    }
    if (!cerrado && !horarioEspecial && !notaLimpia) {
      return setError('Márcalo cerrado, ponle un horario especial o escribe una nota.');
    }
    if (!cerrado && horarioEspecial && cierre <= apertura) return setError('La hora de cierre tiene que ser después de la de apertura.');
    return onGuardar(dia.fecha, {
      cerrado,
      apertura: !cerrado && horarioEspecial ? apertura : null,
      cierre: !cerrado && horarioEspecial ? cierre : null,
      nota: notaLimpia || null,
    });
  };

  const opcion = (activa) => `flex-1 rounded-xl border py-2.5 text-sm font-bold transition-colors ${activa ? 'border-red-600 bg-red-600 text-white' : 'border-white/10 text-gray-300 hover:bg-white/10'}`;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4" onMouseDown={(e) => e.target === e.currentTarget && onCancelar()}>
      <div role="dialog" aria-modal="true" aria-labelledby="titulo-dia" className="w-full max-w-md rounded-2xl border border-white/10 bg-[#0a0a0a] p-6 shadow-2xl">
        <h3 id="titulo-dia" className="text-lg font-black text-white first-letter:uppercase">{fechaLarga(dia.fecha)}</h3>
        <p className="mt-1 text-xs text-gray-500">
          Ahora: {descripcionDia(dia)}{dia.especial ? ' (cambio propio de este día)' : ''}.
        </p>

        <div className="mt-4 flex gap-2" role="group" aria-label="¿Abre ese día?">
          <button type="button" aria-pressed={!cerrado} onClick={elegirAbierto} className={opcion(!cerrado)}>Abierto</button>
          <button type="button" aria-pressed={cerrado} onClick={() => setCerrado(true)} className={opcion(cerrado)}>Cerrado</button>
        </div>

        {!cerrado && (
          <div className="mt-4 space-y-3">
            <label className="flex items-center gap-3 text-sm text-gray-300">
              <input type="checkbox" checked={horarioEspecial} disabled={!abreNormalmente}
                onChange={(e) => setHorarioEspecial(e.target.checked)} className="size-4 accent-red-600" />
              Horario especial ese día
            </label>
            {horarioEspecial && (
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <CampoHora id="dia-apertura" etiqueta="Abre" value={apertura} onChange={setApertura} />
                <CampoHora id="dia-cierre" etiqueta="Cierra" value={cierre} onChange={setCierre} conError={Boolean(error) && cierre <= apertura} />
              </div>
            )}
          </div>
        )}

        <label className="mt-4 block text-xs font-bold uppercase text-gray-500">Nota para los socios (opcional)
          <textarea rows={2} maxLength={200} value={nota} onChange={(e) => setNota(e.target.value)}
            placeholder={cerrado ? 'Ej. Cerrado por Navidad' : 'Ej. Hoy cerramos temprano por mantenimiento'}
            className="campo-sistema mt-2 w-full resize-none rounded-xl border border-white/10 bg-[#151515] p-3 text-sm normal-case text-white outline-none" />
        </label>

        {error && <p role="alert" className="mt-3 text-xs font-bold text-error">{error}</p>}

        <div className="mt-5 flex flex-wrap gap-2">
          {dia.especial && (
            <button type="button" onClick={() => onGuardar(dia.fecha, null)} className="min-h-11 w-full rounded-xl border border-amber-400/40 px-3 text-sm font-bold text-amber-300 hover:bg-amber-400/10">
              Volver al horario general
            </button>
          )}
          <button type="button" onClick={onCancelar} className="min-h-11 flex-1 rounded-xl border border-white/15 text-sm text-gray-300">Cancelar</button>
          <button type="button" onClick={guardar} className="min-h-11 flex-1 rounded-xl bg-red-600 text-sm font-bold text-white hover:bg-red-700">Guardar</button>
        </div>
      </div>
    </div>
  );
};

export default Horario;
