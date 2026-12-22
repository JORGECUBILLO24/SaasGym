import { useEffect, useMemo, useRef, useState } from 'react';
import { CalendarDays, ChevronDown, ChevronLeft, ChevronRight, ChevronUp, Clock } from 'lucide-react';
import {
  MESES_CORTOS, MESES_LARGOS, SEMANA_CALENDARIO, a12, a24, cabeceraFecha, fechaDesdeIso, fechaLarga, isoDesdeFecha, semanasDelMes,
} from '../utils/horario';
import './SelectorFechaHora.css';

// Selector de fecha y hora con el estilo Material que pidió Jorge: cabecera gris con la fecha
// («Dom, Sep 29») y la hora con sus íconos, el mes con flechas, la semana D L MX M J V S, un
// reloj circular con AM/PM y los botones Cancelar y Ok. Nadie escribe fechas ni horas a mano.

const HORAS = [12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11];
const MINUTOS = [0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55];
const hoyIso = () => isoDesdeFecha(new Date());

/** Posición de un número en la esfera: índice 0 arriba, en el sentido del reloj. */
const posicion = (indice) => {
  const angulo = ((indice * 30) - 90) * (Math.PI / 180);
  return { left: `${50 + 41 * Math.cos(angulo)}%`, top: `${50 + 41 * Math.sin(angulo)}%` };
};

/**
 * @param modo     'fecha', 'hora' o 'fechaHora'
 * @param fecha    «2026-09-29» (modo con fecha)
 * @param hora     «21:20», en 24 h (modo con hora)
 * @param onAceptar recibe { fecha, hora } con la hora en 24 h
 */
export const DialogoFechaHora = ({ modo = 'fecha', fecha, hora, min, max, titulo, onAceptar, onCancelar }) => {
  const conFecha = modo !== 'hora';
  const conHora = modo !== 'fecha';
  const [vista, setVista] = useState(conFecha ? 'fecha' : 'hora');
  const [dia, setDia] = useState(fecha || hoyIso());
  const inicial = fechaDesdeIso(fecha || hoyIso());
  const [mes, setMes] = useState({ anio: inicial.getFullYear(), mes: inicial.getMonth() });
  const [hh, mm] = (hora && /^\d{2}:\d{2}$/.test(hora) ? hora : '06:00').split(':').map(Number);
  const [horaSel, setHoraSel] = useState(hh % 12 === 0 ? 12 : hh % 12);
  const [minutoSel, setMinutoSel] = useState(mm - (mm % 5));
  const [periodo, setPeriodo] = useState(hh < 12 ? 'AM' : 'PM');
  const [paso, setPaso] = useState('hora');
  // Al tocar «Diciembre de 2026» se eligen los meses (con el año y sus flechas); luego vuelven los días.
  const [eligiendoMes, setEligiendoMes] = useState(false);
  const dialogo = useRef(null);
  const cancelar = useRef(onCancelar);
  useEffect(() => { cancelar.current = onCancelar; }, [onCancelar]);

  // Al abrir: foco en lo elegido y Escape cancela. Solo una vez, para no robar el foco al elegir.
  useEffect(() => {
    dialogo.current?.querySelector('.sfh-cuerpo [aria-pressed="true"]')?.focus();
    const alTeclear = (evento) => { if (evento.key === 'Escape') cancelar.current(); };
    window.addEventListener('keydown', alTeclear);
    return () => window.removeEventListener('keydown', alTeclear);
  }, []);

  const hora24 = `${String((horaSel % 12) + (periodo === 'PM' ? 12 : 0)).padStart(2, '0')}:${String(minutoSel).padStart(2, '0')}`;
  const dias = useMemo(() => semanasDelMes(mes.anio, mes.mes), [mes]);
  const moverMes = (paso) => setMes(({ anio, mes: m }) => {
    const nuevo = new Date(anio, m + paso, 1);
    return { anio: nuevo.getFullYear(), mes: nuevo.getMonth() };
  });
  const fueraDeRango = (iso) => (min && iso < min) || (max && iso > max);

  const elegirNumero = (valor) => {
    if (paso === 'hora') {
      setHoraSel(valor);
      setPaso('minuto');
    } else {
      setMinutoSel(valor);
    }
  };

  const numeros = paso === 'hora' ? HORAS : MINUTOS;
  const seleccionado = paso === 'hora' ? horaSel : minutoSel;
  const indiceAguja = numeros.indexOf(seleccionado);

  return (
    <div className="sfh-fondo" onMouseDown={(e) => { if (e.target === e.currentTarget) onCancelar(); }}>
      <div ref={dialogo} role="dialog" aria-modal="true" aria-label={titulo || (conFecha ? 'Elegir fecha' : 'Elegir hora')} className="sfh-dialogo">
        <div className="sfh-cabecera">
          {conFecha && (
            <button type="button" className="sfh-cabecera-boton" aria-pressed={vista === 'fecha'} onClick={() => setVista('fecha')}
              aria-label={`Fecha: ${fechaLarga(dia)}`}>
              <CalendarDays size={22} aria-hidden="true" /> {cabeceraFecha(dia)}
            </button>
          )}
          {conHora && (
            <div className="sfh-cabecera-boton" style={{ cursor: 'default', opacity: vista === 'hora' ? 1 : 0.6 }}>
              <Clock size={22} aria-hidden="true" />
              <span>
                <button type="button" className="sfh-cabecera-hora-parte" aria-pressed={vista === 'hora' && paso === 'hora'}
                  aria-label="Cambiar la hora" onClick={() => { setVista('hora'); setPaso('hora'); }}>
                  {String(horaSel).padStart(2, '0')}
                </button>
                :
                <button type="button" className="sfh-cabecera-hora-parte" aria-pressed={vista === 'hora' && paso === 'minuto'}
                  aria-label="Cambiar los minutos" onClick={() => { setVista('hora'); setPaso('minuto'); }}>
                  {String(minutoSel).padStart(2, '0')}
                </button>
                {' '}{periodo}
              </span>
            </div>
          )}
        </div>

        <div className="sfh-cuerpo">
          {vista === 'fecha' && eligiendoMes ? (
            <>
              <div className="sfh-mes">
                <button type="button" className="sfh-flecha" aria-label="Año anterior"
                  onClick={() => setMes(({ anio, mes: m }) => ({ anio: anio - 1, mes: m }))}><ChevronLeft size={20} /></button>
                <button type="button" className="sfh-titulo-mes" aria-label={`Año ${mes.anio}: volver a los días`}
                  onClick={() => setEligiendoMes(false)}>
                  {mes.anio} <ChevronUp size={16} aria-hidden="true" />
                </button>
                <button type="button" className="sfh-flecha" aria-label="Año siguiente"
                  onClick={() => setMes(({ anio, mes: m }) => ({ anio: anio + 1, mes: m }))}><ChevronRight size={20} /></button>
              </div>
              <div className="sfh-meses" role="group" aria-label={`Meses de ${mes.anio}`}>
                {MESES_CORTOS.map((corto, m) => {
                  const primero = `${mes.anio}-${String(m + 1).padStart(2, '0')}-01`;
                  const ultimo = isoDesdeFecha(new Date(mes.anio, m + 1, 0));
                  const sinDias = (min && ultimo < min) || (max && primero > max);
                  const elegido = dia.slice(0, 7) === primero.slice(0, 7);
                  return (
                    <button key={corto} type="button" className="sfh-mes-opcion" aria-pressed={elegido}
                      aria-label={`${MESES_LARGOS[m]} de ${mes.anio}`} disabled={sinDias}
                      onClick={() => { setMes({ anio: mes.anio, mes: m }); setEligiendoMes(false); }}>
                      {corto}
                    </button>
                  );
                })}
              </div>
            </>
          ) : vista === 'fecha' ? (
            <>
              <div className="sfh-mes">
                <button type="button" className="sfh-flecha" aria-label="Mes anterior" onClick={() => moverMes(-1)}><ChevronLeft size={20} /></button>
                <button type="button" className="sfh-titulo-mes" aria-live="polite" aria-haspopup="true"
                  aria-label={`${MESES_LARGOS[mes.mes]} de ${mes.anio}: elegir otro mes`}
                  onClick={() => setEligiendoMes(true)}>
                  {MESES_LARGOS[mes.mes].replace(/^./, (l) => l.toUpperCase())} de {mes.anio} <ChevronDown size={16} aria-hidden="true" />
                </button>
                <button type="button" className="sfh-flecha" aria-label="Mes siguiente" onClick={() => moverMes(1)}><ChevronRight size={20} /></button>
              </div>
              <div className="sfh-semana" aria-hidden="true">
                {SEMANA_CALENDARIO.map((d) => <span key={d.largo} title={d.largo}>{d.corto}</span>)}
              </div>
              <div className="sfh-dias">
                {dias.map((d) => {
                  const iso = isoDesdeFecha(d);
                  const delMes = d.getMonth() === mes.mes;
                  return (
                    <button key={iso} type="button" tabIndex={delMes ? 0 : -1} aria-hidden={!delMes}
                      className={`sfh-dia ${delMes ? '' : 'sfh-dia--fuera'} ${iso === hoyIso() ? 'sfh-dia--hoy' : ''}`}
                      aria-pressed={iso === dia} aria-label={fechaLarga(iso)} disabled={!delMes || fueraDeRango(iso)}
                      onClick={() => { setDia(iso); if (conHora) setVista('hora'); }}>
                      {d.getDate()}
                    </button>
                  );
                })}
              </div>
            </>
          ) : (
            <div className="sfh-reloj-zona">
              <div className="sfh-reloj" role="group" aria-label={paso === 'hora' ? 'Elige la hora' : 'Elige los minutos'}>
                {indiceAguja >= 0 && (
                  <span className="sfh-reloj-aguja" style={{ transform: `rotate(${indiceAguja * 30 + 180}deg)` }} />
                )}
                <span className="sfh-reloj-centro" />
                {numeros.map((n, i) => (
                  <button key={n} type="button" className="sfh-numero" style={posicion(i)} aria-pressed={n === seleccionado}
                    aria-label={paso === 'hora' ? `${n} en punto` : `${String(n).padStart(2, '0')} minutos`}
                    onClick={() => elegirNumero(n)}>
                    {paso === 'hora' ? n : String(n).padStart(2, '0')}
                  </button>
                ))}
              </div>
              <div className="sfh-periodo" role="group" aria-label="AM o PM">
                {['AM', 'PM'].map((p) => (
                  <button key={p} type="button" aria-pressed={periodo === p} onClick={() => setPeriodo(p)}>{p}</button>
                ))}
              </div>
            </div>
          )}
        </div>

        <div className="sfh-acciones">
          <button type="button" className="sfh-accion" onClick={onCancelar}>Cancelar</button>
          <button type="button" className="sfh-accion" onClick={() => onAceptar({ fecha: conFecha ? dia : undefined, hora: conHora ? hora24 : undefined })}>Ok</button>
        </div>
      </div>
    </div>
  );
};

const claseCampo = 'sfh-campo campo-sistema rounded-xl border border-white/10 bg-[#111] text-sm text-white outline-none transition-all focus:border-red-600';

/** Campo de fecha: muestra «29 de septiembre de 2026» y abre el calendario. Valor «2026-09-29». */
export const CampoFecha = ({ id, etiqueta, value, onChange, min, max, placeholder = 'Elegir fecha' }) => {
  const [abierto, setAbierto] = useState(false);
  return (
    <div>
      {etiqueta && <label htmlFor={id} className="mb-2 block text-xs font-bold uppercase text-gray-500">{etiqueta}</label>}
      <button id={id} type="button" className={claseCampo} onClick={() => setAbierto(true)} aria-haspopup="dialog" aria-expanded={abierto}>
        <CalendarDays size={17} className="shrink-0 text-gray-500" aria-hidden="true" />
        <span className={value ? '' : 'sfh-campo-vacio'}>{value ? fechaLarga(value) : placeholder}</span>
      </button>
      {abierto && (
        <DialogoFechaHora modo="fecha" fecha={value} min={min} max={max} titulo={etiqueta}
          onCancelar={() => setAbierto(false)}
          onAceptar={({ fecha }) => { setAbierto(false); onChange(fecha); }} />
      )}
    </div>
  );
};

/**
 * Campo de hora: muestra «06:00 AM» y abre el reloj. El valor va en 24 h («06:00»); con
 * formato12 lee y entrega «06:00 AM» (las sucursales lo guardan así).
 */
export const CampoHora = ({ id, etiqueta, value, onChange, formato12 = false, placeholder = 'Elegir hora', conError = false }) => {
  const [abierto, setAbierto] = useState(false);
  const valor24 = value ? a24(value) : '';
  return (
    <div>
      {etiqueta && <label htmlFor={id} className="mb-2 block text-xs font-bold uppercase text-gray-500">{etiqueta}</label>}
      <button id={id} type="button" className={claseCampo} onClick={() => setAbierto(true)} aria-haspopup="dialog" aria-expanded={abierto} aria-invalid={conError}>
        <Clock size={17} className="shrink-0 text-gray-500" aria-hidden="true" />
        <span className={valor24 ? '' : 'sfh-campo-vacio'}>{valor24 ? a12(valor24) : placeholder}</span>
      </button>
      {abierto && (
        <DialogoFechaHora modo="hora" hora={valor24 || undefined} titulo={etiqueta}
          onCancelar={() => setAbierto(false)}
          onAceptar={({ hora }) => { setAbierto(false); onChange(formato12 ? a12(hora) : hora); }} />
      )}
    </div>
  );
};
