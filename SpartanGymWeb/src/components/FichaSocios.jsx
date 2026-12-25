import { useEffect, useMemo, useState } from 'react';
import { AlertCircle, CalendarCheck, CreditCard, Flame, Gift, IdCard, Mail, MapPin, Pencil, Phone, Search, UserRound } from 'lucide-react';
import Avatar from './Avatar';
import EditarSocioModal from './EditarSocioModal';
import { filtrarSocios } from './BuscadorSocio';
import { sociosApi } from '../services/api';
import { claseEstado, textoVisible, plural } from '../utils/textos';

// HU-07: recepción busca a un socio por nombre o cédula y ve sus datos, su membresía, su racha
// de asistencia y sus últimas asistencias. La API ya limita el listado y la ficha a la sucursal
// de quien consulta.

const MAXIMO_RESULTADOS = 8;

const nombreCompleto = (socio) => [socio?.nombres, socio?.apellidos].filter(Boolean).join(' ').trim() || socio?.email || 'Socio';

const formatoFecha = new Intl.DateTimeFormat('es-NI', { day: '2-digit', month: 'short', year: 'numeric' });
const formatoFechaHora = new Intl.DateTimeFormat('es-NI', { weekday: 'short', day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });

// «2026-12-03» se lee como fecha local (sin desplazarla por la zona horaria).
const fecha = (iso) => {
  if (!iso) return '—';
  const [anio, mes, dia] = String(iso).slice(0, 10).split('-').map(Number);
  return formatoFecha.format(new Date(anio, mes - 1, dia));
};

// Una fecha mal formada no debe tumbar la ficha entera: se muestra tal como llegó.
const fechaHora = (iso) => {
  const valor = new Date(iso);
  return Number.isNaN(valor.getTime()) ? String(iso ?? '—') : formatoFechaHora.format(valor);
};

// La API da el número de la falta que apaga la racha (3): el socio puede faltar uno menos.
const textoFaltas = (faltasMes, faltasPermitidas) => {
  const hechas = faltasMes ?? 0;
  const margen = Math.max(0, faltasPermitidas - 1 - hechas);
  if (margen === 0) return 'No puede faltar más este mes: una falta y pierde la racha.';
  const unidad = margen === 1 ? 'día' : 'días';
  return hechas === 0 ? `Puede faltar ${margen} ${unidad} este mes.` : `Puede faltar ${margen} ${unidad} más este mes.`;
};

const NIVELES_RACHA = {
  APAGADA: { texto: 'Sin racha', color: 'text-gray-500' },
  ENCENDIDA: { texto: 'Encendida', color: 'text-orange-400' },
  EPICA: { texto: 'Épica', color: 'text-purple-400' },
  LEGENDARIA: { texto: 'Legendaria', color: 'text-fuchsia-400' },
};

const dias = (n) => `${n} ${n === 1 ? 'día' : 'días'}`;

// Una entrada rechazada (sin membresía, suspendido, cuenta desactivada) queda en el historial
// pero no cuenta para la racha; recepción la ve marcada. Las antiguas no traen estado.
const rechazada = (asistencia) => Boolean(asistencia?.estado) && asistencia.estado !== 'Permitido';

const FichaSocios = ({ esAdministrador = false }) => {
  const [socios, setSocios] = useState([]);
  const [consulta, setConsulta] = useState('');
  const [seleccionadoId, setSeleccionadoId] = useState(null);
  const [ficha, setFicha] = useState(null);
  const [cargandoFicha, setCargandoFicha] = useState(false);
  const [error, setError] = useState('');
  const [editando, setEditando] = useState(false);
  const [soloSinSucursal, setSoloSinSucursal] = useState(false);

  useEffect(() => {
    sociosApi.listar()
      .then((lista) => setSocios(Array.isArray(lista) ? lista : []))
      .catch(() => setError('No se pudo cargar la lista de socios.'));
  }, []);

  const sinSucursal = useMemo(() => socios.filter((socio) => !socio.sucursalId), [socios]);
  const hayConsulta = consulta.trim().length > 0;
  const filtrando = soloSinSucursal && sinSucursal.length > 0;
  const resultados = useMemo(() => {
    if (!filtrando) return filtrarSocios(socios, consulta).slice(0, MAXIMO_RESULTADOS);
    return consulta.trim()
      ? filtrarSocios(sinSucursal, consulta)
      : [...sinSucursal].sort((a, b) => nombreCompleto(a).localeCompare(nombreCompleto(b), 'es'));
  }, [socios, sinSucursal, consulta, filtrando]);

  const abrirFicha = async (socioId) => {
    setSeleccionadoId(socioId);
    setCargandoFicha(true);
    setError('');
    try {
      setFicha(await sociosApi.ficha(socioId));
    } catch (errorApi) {
      setFicha(null);
      setError(errorApi.message || 'No se pudo abrir la ficha del socio.');
    } finally {
      setCargandoFicha(false);
    }
  };

  const alGuardar = async (actualizado) => {
    setEditando(false);
    setSocios((lista) => lista.map((s) => (String(s.id) === String(actualizado?.id) ? { ...s, ...actualizado } : s)));
    if (seleccionadoId) await abrirFicha(seleccionadoId);
  };

  return (
    <div className="workspace-page w-full text-white">
      <div className="relative max-w-xl">
        <label htmlFor="buscar-ficha" className="mb-2 block text-xs font-black uppercase tracking-widest text-gray-500">
          Buscar socio por nombre o cédula
        </label>
        <Search className="absolute bottom-3 left-3 text-gray-600" size={16} />
        <input
          id="buscar-ficha"
          type="search"
          value={consulta}
          onChange={(evento) => setConsulta(evento.target.value)}
          placeholder="Ej. Ana López o 001-010190-0001A"
          autoComplete="off"
          className="w-full rounded-xl border border-white/5 bg-[#0d0d0d] py-2.5 pl-10 pr-4 text-sm text-white outline-none focus:border-red-600"
        />
      </div>

      {esAdministrador && sinSucursal.length > 0 && (
        <button
          type="button"
          aria-pressed={soloSinSucursal}
          onClick={() => setSoloSinSucursal((activo) => !activo)}
          className={`min-h-11 self-start rounded-xl border px-4 text-sm font-bold transition-colors ${soloSinSucursal ? 'border-amber-500/60 bg-amber-500/15 text-amber-200' : 'border-white/10 text-gray-300 hover:bg-white/5'}`}
        >
          Sin sucursal ({sinSucursal.length})
        </button>
      )}

      {(hayConsulta || filtrando) && (
        <ul aria-label="Resultados de la búsqueda" className="max-h-96 max-w-xl divide-y divide-white/5 overflow-y-auto rounded-xl border border-white/10 bg-[#0d0d0d]">
          {resultados.map((socio) => (
            <li key={socio.id}>
              <button
                type="button"
                onClick={() => abrirFicha(socio.id)}
                className={`flex w-full items-center gap-3 px-4 py-3 text-left text-sm transition-colors hover:bg-white/5 ${String(socio.id) === String(seleccionadoId) ? 'bg-white/5' : ''}`}
              >
                <UserRound size={16} className="shrink-0 text-gray-500" />
                <span className="min-w-0 flex-1 truncate font-bold">{nombreCompleto(socio)}</span>
                {socio.cedula && <span className="shrink-0 font-mono text-xs text-gray-500">{socio.cedula}</span>}
              </button>
            </li>
          ))}
          {!resultados.length && (
            <li role="status" className="px-4 py-6 text-center text-sm text-gray-500">
              No se encontró ningún socio con «{consulta.trim()}»{filtrando ? ' sin sucursal' : ' en tu sucursal'}.
            </li>
          )}
        </ul>
      )}

      {error && (
        <div role="alert" className="flex max-w-xl items-center gap-2 rounded-xl border border-error/30 bg-error/10 p-3 text-xs font-bold text-error">
          <AlertCircle size={15} /> {error}
        </div>
      )}

      {cargandoFicha && <p className="text-sm text-gray-500">Cargando ficha...</p>}

      {ficha && !cargandoFicha && (
        <section aria-label={`Ficha de ${nombreCompleto(ficha.socio)}`} className="grid gap-4 lg:grid-cols-3">
          <article className="rounded-2xl border border-white/10 bg-[#090909] p-5 lg:col-span-2">
            <div className="flex flex-wrap items-start gap-4">
              <Avatar fotoUrl={ficha.socio.fotoUrl} nombre={nombreCompleto(ficha.socio)} email={ficha.socio.email} tamano={64} respaldo="SO" />
              <div className="min-w-0 flex-1">
                <h3 className="break-words text-xl font-black">{nombreCompleto(ficha.socio)}</h3>
                <p className="text-xs text-gray-500">{ficha.socio.sucursal || 'Sin sucursal'}</p>
                {ficha.socio.estadoAcceso && (
                  <span className={`mt-2 inline-block rounded-full border px-2.5 py-0.5 text-xs font-black uppercase tracking-wide ${claseEstado(ficha.socio.estadoAcceso)}`}>
                    {ficha.socio.estadoAcceso}
                  </span>
                )}
              </div>
              <button
                type="button"
                onClick={() => setEditando(true)}
                className="flex items-center gap-2 rounded-xl border border-white/10 px-3 py-2 text-xs font-bold text-gray-300 transition-colors hover:bg-white/10"
              >
                <Pencil size={14} /> Editar datos
              </button>
            </div>
            <dl className="mt-5 grid gap-3 sm:grid-cols-2">
              <Dato icono={<IdCard size={14} />} etiqueta="Cédula" valor={ficha.socio.cedula} />
              <Dato icono={<Mail size={14} />} etiqueta="Correo" valor={ficha.socio.email} />
              <Dato icono={<Phone size={14} />} etiqueta="Teléfono" valor={ficha.socio.telefono} />
              <Dato icono={<MapPin size={14} />} etiqueta="Dirección" valor={ficha.socio.direccion} />
            </dl>
          </article>

          <article className="rounded-2xl border border-white/10 bg-[#090909] p-5">
            <h4 className="mb-3 flex items-center gap-2 text-xs font-black uppercase tracking-widest text-gray-500">
              <CreditCard size={14} /> Membresía
            </h4>
            {ficha.membresia ? (
              <dl className="space-y-2 text-sm">
                <p className="text-lg font-black">{ficha.membresia.tipo}</p>
                <Fila etiqueta="Desde" valor={fecha(ficha.membresia.fechaInicio)} />
                <Fila etiqueta="Vence" valor={fecha(ficha.membresia.fechaVencimiento)} />
                <Fila
                  etiqueta="Quedan"
                  valor={ficha.membresia.diasRestantes === 0 ? 'Vence hoy' : plural(ficha.membresia.diasRestantes, 'día', 'días')}
                />
              </dl>
            ) : (
              <p className="text-sm text-gray-500">Sin membresía activa.</p>
            )}
          </article>

          {ficha.racha && <RachaFicha racha={ficha.racha} />}

          <article className="rounded-2xl border border-white/10 bg-[#090909] p-5 lg:col-span-3">
            <h4 className="mb-3 flex items-center gap-2 text-xs font-black uppercase tracking-widest text-gray-500">
              <CalendarCheck size={14} /> Últimas asistencias
            </h4>
            {ficha.ultimasAsistencias.length ? (
              <ol className="grid gap-2 sm:grid-cols-2 lg:grid-cols-5">
                {ficha.ultimasAsistencias.map((asistencia) => (
                  <li
                    key={asistencia.id}
                    className={`rounded-xl border px-3 py-2 text-xs ${rechazada(asistencia) ? 'border-aviso/30 bg-aviso/5 text-gray-400' : 'border-white/5 bg-black/20 text-gray-300'}`}
                  >
                    <span className="capitalize">{fechaHora(asistencia.fechaHora)}</span>
                    {rechazada(asistencia) && (
                      <span className="mt-0.5 block text-xs font-bold text-aviso">Rechazada: {textoVisible(asistencia.estado)}</span>
                    )}
                  </li>
                ))}
              </ol>
            ) : (
              <p className="text-sm text-gray-500">Todavía no registra asistencias.</p>
            )}
          </article>
        </section>
      )}

      {editando && ficha && (
        <EditarSocioModal socio={ficha.socio} puedeCambiarSucursal={esAdministrador} onCerrar={() => setEditando(false)} onGuardado={alGuardar} />
      )}
    </div>
  );
};

const RachaFicha = ({ racha }) => {
  const nivel = NIVELES_RACHA[racha.nivel] ?? NIVELES_RACHA.APAGADA;
  return (
    <article aria-label="Racha de asistencia" className="rounded-2xl border border-white/10 bg-[#090909] p-5 lg:col-span-3">
      <h4 className="mb-3 flex items-center gap-2 text-xs font-black uppercase tracking-widest text-gray-500">
        <Flame size={14} /> Racha de asistencia
      </h4>
      <div className="flex flex-wrap items-end gap-x-6 gap-y-2">
        <p className="text-2xl font-black">
          {dias(racha.racha)} <span className={`text-sm font-bold ${nivel.color}`}>{nivel.texto}</span>
        </p>
        {racha.racha === 0 && racha.diasParaEncender > 0 && racha.diasParaEncender < 7 && (
          <p className="text-xs text-gray-500">Le faltan {dias(racha.diasParaEncender)} de asistencia para ganar la racha.</p>
        )}
        <p className="text-xs text-gray-500">
          {racha.racha > 0 && !racha.fueHoy ? 'Aún no entra hoy.' : null}
          {racha.racha > 0 && racha.fueHoy ? 'Ya entró hoy.' : null}
        </p>
        <p className="text-xs text-gray-500">Mejor racha: {dias(racha.mejorRacha)}</p>
        {racha.racha > 0 && racha.faltasPermitidasMes > 0 && (
          <p className="text-xs text-gray-500">{textoFaltas(racha.faltasMes, racha.faltasPermitidasMes)}</p>
        )}
      </div>
      {racha.alcanzadas?.length > 0 && (
        <div className="mt-4 space-y-2">
          <p className="text-xs font-black uppercase tracking-widest text-gray-500">Recompensas alcanzadas</p>
          <div className="flex flex-wrap gap-2">
            {racha.alcanzadas.map((r) => (
              <span key={r.id} className="flex items-center gap-1.5 rounded-full border border-amber-400/30 bg-amber-400/10 px-3 py-1 text-xs font-bold text-amber-300">
                <Gift size={12} /> {r.titulo}
                <span className="font-normal">({dias(r.dias)})</span>
              </span>
            ))}
          </div>
        </div>
      )}
      {racha.siguiente && (
        <p className="mt-3 text-xs text-gray-500">
          Siguiente: {racha.siguiente.recompensa.titulo}, le faltan {dias(racha.siguiente.diasFaltantes)}.
        </p>
      )}
    </article>
  );
};

const Dato = ({ icono, etiqueta, valor }) => (
  <div className="rounded-xl border border-white/5 bg-black/20 p-3">
    <dt className="flex items-center gap-1.5 text-xs font-black uppercase tracking-widest text-gray-500">{icono} {etiqueta}</dt>
    <dd className="mt-1 break-words text-sm font-bold">{valor || '—'}</dd>
  </div>
);

const Fila = ({ etiqueta, valor }) => (
  <div className="flex justify-between gap-2">
    <dt className="text-gray-500">{etiqueta}</dt>
    <dd className="font-bold">{valor}</dd>
  </div>
);

export default FichaSocios;
