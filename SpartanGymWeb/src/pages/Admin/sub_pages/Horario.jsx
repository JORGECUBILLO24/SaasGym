import { useCallback, useMemo, useRef, useState } from 'react';
import { CalendarCog, CalendarDays, ChevronLeft, ChevronRight, StickyNote } from 'lucide-react';
import { horarioApi } from '../../../services/api';
import {
  Aviso, Boton, Campo, Dialogo, Encabezado, enfocarPrimerError, ErrorCampo, Formulario, Opciones, Pantalla, Seccion,
} from '../../../components/pantalla/Pantalla';
import { AvisoCarga, ErrorCarga, Vacio } from '../../../components/pantalla/Estados';
import { SelectorDias } from '../../../components/SelectorHorario';
import { CampoHora, DialogoFechaHora } from '../../../components/SelectorFechaHora';
import {
  MESES_CORTOS, MESES_LARGOS, SEMANA_CALENDARIO, a12, abreSegunGeneral, fechaLarga, isoDesdeFecha, semanasDelMes, textoDias,
} from '../../../utils/horario';
import { useCarga } from '../../../utils/useCarga';
import './horario.css';
import { plural } from '../../../utils/textos';

// Horario del gimnasio: el calendario del mes ya armado, donde se toca un día para ponerle una nota,
// otro horario o marcarlo cerrado, y un formulario con el horario general (días, horas y meses).
// El socio ve todo esto en la app, y la racha no cuenta como falta un día en que no se abrió.

const mesClave = (anio, mes) => `${anio}-${String(mes + 1).padStart(2, '0')}`;
const hoy = new Date();
const textoMeses = (total) => plural(total, 'mes', 'meses');
const HORARIO_INICIAL = { diasSemana: ['LU', 'MA', 'MI', 'JU', 'VI', 'SA'], apertura: '06:00', cierre: '21:00', meses: [] };

const Horario = () => {
  const [general, setGeneral] = useState(null);
  const [mes, setMes] = useState({ anio: hoy.getFullYear(), mes: hoy.getMonth() });
  const [dias, setDias] = useState({});
  const [diaEditando, setDiaEditando] = useState(null);
  const [mensaje, setMensaje] = useState(null);
  const [editando, setEditando] = useState(false);
  const [elegirFecha, setElegirFecha] = useState(false);
  // Día elegido en el selector de fecha: se abre en cuanto llega el horario de su mes.
  const diaPendiente = useRef(null);
  const seccion = useRef(null);

  const celdas = useMemo(() => semanasDelMes(mes.anio, mes.mes), [mes]);

  const cargar = useCallback(async () => {
    const respuesta = await horarioApi.consultar(isoDesdeFecha(celdas[0]), isoDesdeFecha(celdas[celdas.length - 1]));
    setGeneral(respuesta.general);
    const porFecha = Object.fromEntries(respuesta.dias.map((d) => [d.fecha, d]));
    // Se suman a los ya leídos: si se cambia de mes rápido, una respuesta atrasada no borra el mes actual.
    setDias((actual) => ({ ...actual, ...porFecha }));
    const pendiente = diaPendiente.current;
    if (pendiente && porFecha[pendiente]) {
      diaPendiente.current = null;
      setDiaEditando(porFecha[pendiente]);
    }
  }, [celdas]);

  const carga = useCarga(cargar);
  const cargando = carga.estado === 'cargando';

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

  const moverMes = (paso) => setMes(({ anio, mes: m }) => {
    const nuevo = new Date(anio, m + paso, 1);
    return { anio: nuevo.getFullYear(), mes: nuevo.getMonth() };
  });

  const guardado = async (texto) => {
    setMensaje({ tipo: 'exito', texto });
    await carga.recargar();
  };

  if (editando) {
    return (
      <HorarioGeneral
        general={general}
        onVolver={() => setEditando(false)}
        onGuardado={(total) => {
          setEditando(false);
          return guardado(`Horario aplicado en ${textoMeses(total)}. Los socios ya lo ven en la app.`);
        }}
      />
    );
  }

  const abrirGeneral = () => { setMensaje(null); setEditando(true); };
  const reintentar = () => {
    seccion.current?.focus({ preventScroll: true });
    carga.reintentar();
  };
  // Un día suelto se puede marcar aunque no haya horario general: entonces el calendario sí se muestra.
  const sinHorario = carga.estado === 'listo' && !general && !celdas.some((fecha) => dias[isoDesdeFecha(fecha)]?.especial);

  return (
    <Pantalla>
      <Encabezado
        titulo="Horario del gimnasio"
        detalle={general
          ? <><strong>{textoDias(general.diasSemana)}, {a12(general.apertura)} a {a12(general.cierre)}</strong>, en {textoMeses(general.meses.length)}.</>
          : cargando ? 'Días y horas en que abre.' : 'Elige los días y las horas en que abre, y en qué meses se aplica.'}
      >
        {!sinHorario && <Boton principal icono={CalendarCog} disabled={carga.estado !== 'listo'} onClick={abrirGeneral}>Cambiar horario general</Boton>}
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}

      {sinHorario ? (
        <section className="pantalla-panel" aria-label="Horario">
          <Vacio
            icono={CalendarDays}
            titulo="Todavía no hay horario"
            detalle="Aquí verás el calendario con los días que abre el gimnasio. Los socios lo ven en la app."
            accion={<Boton principal icono={CalendarCog} onClick={abrirGeneral}>Definir el horario</Boton>}
          />
        </section>
      ) : (
        <section ref={seccion} tabIndex={-1} className="pantalla-panel estado-seccion" aria-labelledby="horario-calendario" aria-busy={cargando}>
          <div className="horario-barra">
            <div>
              <h3 id="horario-calendario">Calendario</h3>
              <p className="pantalla-nota">Toca un día para cerrarlo, darle otro horario o dejar una nota.</p>
            </div>
            <div className="horario-mes">
              <Boton className="pantalla-boton--icono" icono={ChevronLeft} aria-label="Mes anterior" onClick={() => moverMes(-1)} />
              <Boton icono={CalendarDays} aria-haspopup="dialog" aria-live="polite" onClick={() => setElegirFecha(true)}
                aria-label={`${MESES_LARGOS[mes.mes]} de ${mes.anio}: elegir fecha en el calendario`}>
                {MESES_LARGOS[mes.mes].replace(/^./, (l) => l.toUpperCase())} de {mes.anio}
              </Boton>
              <Boton className="pantalla-boton--icono" icono={ChevronRight} aria-label="Mes siguiente" onClick={() => moverMes(1)} />
            </div>
          </div>

          {cargando && <AvisoCarga>Cargando horario…</AvisoCarga>}
          {carga.estado === 'error'
            ? <ErrorCarga titulo="No se pudo cargar el horario" detalle={carga.detalle} onReintentar={reintentar} />
            : <Calendario celdas={celdas} mes={mes.mes} dias={dias} cargando={cargando} onElegir={(dia) => { setMensaje(null); setDiaEditando(dia); }} />}
        </section>
      )}

      {elegirFecha && (
        <DialogoFechaHora modo="fecha" titulo="Ir a una fecha del calendario"
          fecha={hoy.getMonth() === mes.mes && hoy.getFullYear() === mes.anio ? isoDesdeFecha(hoy) : `${mesClave(mes.anio, mes.mes)}-01`}
          onCancelar={() => setElegirFecha(false)}
          onAceptar={({ fecha }) => irAFecha(fecha)} />
      )}
      {diaEditando && (
        <DialogoDia dia={diaEditando} general={general} onCancelar={() => setDiaEditando(null)}
          onGuardado={(fecha, conCambio) => {
            setDiaEditando(null);
            return guardado(`${fechaLarga(fecha)}: ${conCambio ? 'guardado' : 'vuelve al horario general'}.`);
          }} />
      )}
    </Pantalla>
  );
};

const descripcionDia = (dia) => {
  if (!dia) return 'sin datos';
  const base = dia.estado === 'ABIERTO' ? `abierto de ${a12(dia.apertura)} a ${a12(dia.cierre)}`
    : dia.estado === 'CERRADO' ? 'cerrado' : 'sin horario';
  return dia.nota ? `${base}. Nota: ${dia.nota}` : base;
};

/** El mes con cada día según su horario. Mientras carga, los días sin datos quedan como silueta. */
const Calendario = ({ celdas, mes, dias, cargando, onElegir }) => (
  <>
    <div className="horario-semana" aria-hidden="true">
      {SEMANA_CALENDARIO.map((d) => <span key={d.largo} title={d.largo}>{d.largo.slice(0, 2)}</span>)}
    </div>
    <div className="horario-dias" aria-busy={cargando}>
      {celdas.map((fecha) => {
        const iso = isoDesdeFecha(fecha);
        const dia = dias[iso];
        if (fecha.getMonth() !== mes) return <span key={iso} aria-hidden="true" />;
        return (
          <button key={iso} type="button" disabled={!dia} onClick={() => onElegir(dia)}
            aria-label={`${fechaLarga(iso)}: ${descripcionDia(dia)}`}
            aria-current={iso === isoDesdeFecha(hoy) ? 'date' : undefined}
            data-estado={dia?.estado || 'SIN_HORARIO'}
            data-especial={dia?.especial ? '' : undefined}>
            <span>{fecha.getDate()}</span>
            {dia?.estado === 'ABIERTO' && <small className="horario-horas">{a12(dia.apertura)}<br />{a12(dia.cierre)}</small>}
            {dia?.estado === 'CERRADO' && <small>Cerrado</small>}
            {dia?.nota && <StickyNote size={14} aria-hidden="true" />}
          </button>
        );
      })}
    </div>
    <p className="horario-leyenda">
      <span data-especial="">Día con cambio propio</span>
      <span><StickyNote size={14} aria-hidden="true" /> Con nota</span>
      <span data-hoy="">Hoy</span>
    </p>
  </>
);

/** El horario general, que es uno solo: qué días abre, a qué horas y en qué meses rige. */
const HorarioGeneral = ({ general, onVolver, onGuardado }) => {
  const [form, setForm] = useState(() => {
    const base = general || HORARIO_INICIAL;
    return {
      dias: base.diasSemana, apertura: base.apertura, cierre: base.cierre,
      meses: new Set(base.meses?.length ? base.meses : [mesClave(hoy.getFullYear(), hoy.getMonth())]),
    };
  });
  const [anio, setAnio] = useState(hoy.getFullYear());
  // Lo que falta se marca al intentar guardar, no mientras se elige.
  const [intento, setIntento] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');

  const horasMalas = form.cierre <= form.apertura;
  const delAnio = MESES_CORTOS.map((_, m) => mesClave(anio, m));
  const todos = delAnio.every((clave) => form.meses.has(clave));
  const cambiar = (cambios) => { setForm((actual) => ({ ...actual, ...cambios })); setError(''); };
  const cambiarMeses = (claves, poner) => {
    const meses = new Set(form.meses);
    claves.forEach((clave) => (poner ? meses.add(clave) : meses.delete(clave)));
    cambiar({ meses });
  };

  const enviar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setIntento(true);
    if (!form.dias.length || horasMalas || !form.meses.size) {
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setGuardando(true);
    setError('');
    const meses = [...form.meses].sort();
    try {
      await horarioApi.guardarGeneral({ diasSemana: form.dias, apertura: form.apertura, cierre: form.cierre, meses });
      await onGuardado(meses.length);
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar el horario.');
      setGuardando(false);
    }
  };

  return (
    <Formulario
      titulo="Horario general"
      detalle="Uno solo para todo el gimnasio. Los días con cambio propio se quedan como están."
      volver="Volver al calendario"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          {error ? <Aviso tipo="error">{error}</Aviso>
            : <p className="pantalla-nota">{textoDias(form.dias)}, {a12(form.apertura)} a {a12(form.cierre)}, en {textoMeses(form.meses.size)}.</p>}
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Aplicando…' : 'Aplicar horario'}</Boton>
        </>
      )}
    >
      <Seccion titulo="Días y horas">
        <div className="es-ancho" data-error={intento && !form.dias.length ? '' : undefined}>
          <SelectorDias value={form.dias} onChange={(dias) => cambiar({ dias })} error={form.dias.length ? '' : 'Elige al menos un día.'} />
        </div>
        <CampoHora id="horario-apertura" etiqueta="Hora de apertura" value={form.apertura} onChange={(apertura) => cambiar({ apertura })} />
        <div>
          <CampoHora id="horario-cierre" etiqueta="Hora de cierre" value={form.cierre} onChange={(cierre) => cambiar({ cierre })} conError={intento && horasMalas} />
          {intento && horasMalas && <ErrorCampo>La hora de cierre tiene que ser después de la de apertura.</ErrorCampo>}
        </div>
      </Seccion>
      <Seccion titulo="Meses en que se aplica">
        <div className="es-ancho horario-meses" data-error={intento && !form.meses.size ? '' : undefined}>
          <div className="horario-mes">
            <Boton className="pantalla-boton--icono" icono={ChevronLeft} aria-label="Año anterior" onClick={() => setAnio(anio - 1)} />
            <strong aria-live="polite">{anio}</strong>
            <Boton className="pantalla-boton--icono" icono={ChevronRight} aria-label="Año siguiente" onClick={() => setAnio(anio + 1)} />
            <Boton onClick={() => cambiarMeses(delAnio, !todos)}>{todos ? `Quitar todos los meses de ${anio}` : `Todos los meses de ${anio}`}</Boton>
          </div>
          <div role="group" aria-label={`Meses de ${anio}`} className="horario-meses-lista">
            {delAnio.map((clave, m) => (
              <button key={clave} type="button" aria-pressed={form.meses.has(clave)} aria-label={`${MESES_LARGOS[m]} de ${anio}`}
                onClick={() => cambiarMeses([clave], !form.meses.has(clave))}>
                {MESES_CORTOS[m]}
              </button>
            ))}
          </div>
          {intento && !form.meses.size && <ErrorCampo>Elige al menos un mes.</ErrorCampo>}
        </div>
      </Seccion>
    </Formulario>
  );
};

/** Un día del calendario: abierto o cerrado, horario especial opcional y una nota para los socios. */
const DialogoDia = ({ dia, general, onCancelar, onGuardado }) => {
  const abreNormalmente = abreSegunGeneral(general, dia.fecha);
  const [cerrado, setCerrado] = useState(dia.estado === 'CERRADO');
  const conHorasPropias = dia.especial && dia.estado === 'ABIERTO'
    && (!abreNormalmente || dia.apertura !== general?.apertura || dia.cierre !== general?.cierre);
  const [horarioEspecial, setHorarioEspecial] = useState(Boolean(conHorasPropias));
  const [apertura, setApertura] = useState(dia.apertura || general?.apertura || '06:00');
  const [cierre, setCierre] = useState(dia.cierre || general?.cierre || '21:00');
  const [nota, setNota] = useState(dia.nota || '');
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);

  const cambiarEstado = (valor) => {
    setCerrado(valor === 'cerrado');
    // Abrir un día que el horario general no abre necesita sus propias horas.
    if (valor === 'abierto' && !abreNormalmente) setHorarioEspecial(true);
  };

  const enviar = async (datos) => {
    if (enviando) return;
    setEnviando(true);
    setError('');
    try {
      if (datos) await horarioApi.guardarDia(dia.fecha, datos);
      else await horarioApi.quitarDia(dia.fecha);
      await onGuardado(dia.fecha, Boolean(datos));
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar el día.');
      setEnviando(false);
    }
  };

  const guardar = () => {
    const notaLimpia = nota.trim();
    if (!cerrado && !horarioEspecial && !abreNormalmente) {
      return setError('Ese día no abre según el horario general: ponle un horario especial.');
    }
    if (!cerrado && !horarioEspecial && !notaLimpia) {
      return setError('Márcalo cerrado, ponle un horario especial o escribe una nota.');
    }
    if (!cerrado && horarioEspecial && cierre <= apertura) return setError('La hora de cierre tiene que ser después de la de apertura.');
    return enviar({
      cerrado,
      apertura: !cerrado && horarioEspecial ? apertura : null,
      cierre: !cerrado && horarioEspecial ? cierre : null,
      nota: notaLimpia || null,
    });
  };

  return (
    <Dialogo titulo={fechaLarga(dia.fecha)} detalle={`Ahora: ${descripcionDia(dia)}${dia.especial ? ' (cambio propio de este día)' : ''}.`} onCerrar={onCancelar}>
      <Opciones etiqueta="¿Abre ese día?" visible valor={cerrado ? 'cerrado' : 'abierto'} onCambio={cambiarEstado}
        opciones={[{ valor: 'abierto', etiqueta: 'Abierto' }, { valor: 'cerrado', etiqueta: 'Cerrado' }]} />
      {!cerrado && (
        <label className="pantalla-casilla">
          <input type="checkbox" checked={horarioEspecial} disabled={!abreNormalmente} onChange={(e) => setHorarioEspecial(e.target.checked)} />
          Horario especial ese día
        </label>
      )}
      {!cerrado && horarioEspecial && (
        <div className="pantalla-campos horario-dia-horas">
          <CampoHora id="dia-apertura" etiqueta="Abre" value={apertura} onChange={setApertura} />
          <CampoHora id="dia-cierre" etiqueta="Cierra" value={cierre} onChange={setCierre} conError={Boolean(error) && cierre <= apertura} />
        </div>
      )}
      <Campo etiqueta="Nota para los socios" opcional como="textarea" rows={2} maxLength={200} value={nota} onChange={(e) => setNota(e.target.value)}
        placeholder={cerrado ? 'Ej. Cerrado por Navidad' : 'Ej. Hoy cerramos temprano por mantenimiento'} />
      {error && <Aviso tipo="error">{error}</Aviso>}
      <div className="pantalla-dialogo-pie">
        {dia.especial && <Boton className="w-full" disabled={enviando} onClick={() => enviar(null)}>Volver al horario general</Boton>}
        <Boton onClick={onCancelar}>Cancelar</Boton>
        <Boton principal disabled={enviando} onClick={guardar}>{enviando ? 'Guardando…' : 'Guardar'}</Boton>
      </div>
    </Dialogo>
  );
};

export default Horario;
