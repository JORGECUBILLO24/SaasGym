import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CalendarDays, Check, ListChecks, Pencil, Plus, Trash2, UserPlus, X } from 'lucide-react';
import BuscadorSocio from '../components/BuscadorSocio';
import DialogoConfirmar from '../components/DialogoConfirmar';
import { AvisoCarga, ErrorCarga, Vacio } from '../components/pantalla/Estados';
import { Aviso, Boton, Campo, Dialogo, Encabezado, enfocarPrimerError, Formulario, Pantalla, Seccion } from '../components/pantalla/Pantalla';
import { clasesApi, sociosApi, sucursalesApi } from '../services/api';
import { useEnvios } from '../utils/envios';
import { fechaDia, hoyLocal } from '../utils/fechaLocal';
import { plural } from '../utils/textos';
import { useALaVista } from '../utils/useALaVista';
import { useCarga } from '../utils/useCarga';

const DIAS = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

const nombreDia = (fecha) => {
  const faltan = Math.round((Date.parse(fecha) - Date.parse(hoyLocal())) / 86_400_000);
  if (faltan === 0) return 'Hoy';
  if (faltan === 1) return 'Mañana';
  return DIAS[(new Date(`${fecha}T00:00:00Z`).getUTCDay() + 6) % 7];
};

const lugares = ({ cupo, ocupados }) => {
  const quedan = cupo - ocupados;
  if (quedan <= 0) return 'Llena';
  return `${quedan === 1 ? 'Queda' : 'Quedan'} ${plural(quedan, 'lugar', 'lugares')}`;
};

/** Las clases de los próximos siete días. Administración las crea; recepción aparta lugares y pasa lista. */
const Clases = ({ administra = false }) => {
  const [sesiones, setSesiones] = useState([]);
  const [abierta, setAbierta] = useState(null);
  const [editando, setEditando] = useState(null);
  const [aviso, setAviso] = useState(null);
  const avisoRef = useALaVista(aviso);
  const carga = useCarga(useCallback(async () => setSesiones(await clasesApi.semana()), []));
  const dias = useMemo(() => {
    const porFecha = new Map();
    sesiones.forEach((sesion) => porFecha.set(sesion.fecha, [...(porFecha.get(sesion.fecha) ?? []), sesion]));
    return [...porFecha];
  }, [sesiones]);

  if (editando) {
    return (
      <FormularioClase
        clase={editando}
        onVolver={() => setEditando(null)}
        onHecho={async (texto) => { setEditando(null); setAviso(texto); await carga.recargar(); }}
      />
    );
  }

  return (
    <Pantalla>
      <Encabezado titulo="Clases" detalle="Los próximos siete días. Los socios apartan su lugar desde la app.">
        {administra && <Boton principal icono={Plus} onClick={() => setEditando({})}>Nueva clase</Boton>}
      </Encabezado>
      <div ref={avisoRef}>{aviso && <Aviso>{aviso}</Aviso>}</div>

      {carga.estado === 'cargando' && <div className="pantalla-panel"><AvisoCarga>Cargando las clases…</AvisoCarga><p className="pantalla-nota">Cargando las clases…</p></div>}
      {carga.estado === 'error' && <div className="pantalla-panel"><ErrorCarga titulo="No se pudieron cargar las clases" detalle={carga.detalle} onReintentar={carga.reintentar} /></div>}
      {carga.estado === 'listo' && !dias.length && (
        <div className="pantalla-panel">
          <Vacio icono={CalendarDays} titulo="Todavía no hay clases" detalle={administra ? 'Crea la primera con su día, hora y cupo. Se repite cada semana.' : 'Cuando administración cree una, sale aquí.'} />
        </div>
      )}
      {carga.estado === 'listo' && dias.map(([fecha, clases]) => (
        <section key={fecha} aria-labelledby={`dia-${fecha}`} className="pantalla-panel">
          <h3 id={`dia-${fecha}`}>{nombreDia(fecha)}, {fechaDia(fecha)}</h3>
          <ul className="mt-3 divide-y divide-[var(--sp-linea)]">
            {clases.map((sesion) => (
              <li key={sesion.claseId} className="flex flex-wrap items-center gap-x-5 gap-y-3 py-3">
                <strong className="w-14 tabular-nums">{sesion.hora}</strong>
                <div className="min-w-0 flex-1 basis-48">
                  <strong className="block break-words">{sesion.nombre}</strong>
                  <span className="pantalla-nota">{[sesion.instructor, sesion.sucursal, `${sesion.minutos} min`].filter(Boolean).join(', ')}</span>
                </div>
                <div className="basis-36">
                  <span className="block whitespace-nowrap font-semibold">{lugares(sesion)}</span>
                  <span className="pantalla-nota">{sesion.ocupados} de {sesion.cupo}</span>
                </div>
                <div className="pantalla-acciones">
                  <Boton icono={ListChecks} aria-label={`Ver la lista de ${sesion.nombre}, ${fechaDia(fecha)}, ${sesion.hora}`} onClick={() => setAbierta(sesion)}>Lista</Boton>
                  {administra && <Boton icono={Pencil} aria-label={`Editar ${sesion.nombre}`} onClick={() => { setAviso(null); setEditando(sesion); }}>Editar</Boton>}
                </div>
              </li>
            ))}
          </ul>
        </section>
      ))}

      {abierta && <ListaClase sesion={abierta} onCerrar={() => setAbierta(null)} onCambio={carga.recargar} />}
    </Pantalla>
  );
};

/** Quién apartó lugar y quién vino. */
const ListaClase = ({ sesion, onCerrar, onCambio }) => {
  const [reservas, setReservas] = useState([]);
  const [socios, setSocios] = useState([]);
  const [elegido, setElegido] = useState(null);
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');
  const enviar = useEnvios('clases');
  const carga = useCarga(useCallback(async () => {
    const [lista, todos] = await Promise.all([clasesApi.reservas(sesion.claseId, sesion.fecha), sociosApi.listar()]);
    setReservas(lista);
    setSocios(todos);
  }, [sesion]));

  const hacer = async (accion) => {
    setEnviando(true);
    setError('');
    try {
      await accion();
      setReservas(await clasesApi.reservas(sesion.claseId, sesion.fecha));
      onCambio();
      return true;
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar. Inténtalo de nuevo.');
      return false;
    } finally {
      setEnviando(false);
    }
  };

  const apuntar = async () => {
    const asunto = `${sesion.claseId}:${sesion.fecha}:${elegido.id}`;
    if (await hacer(() => enviar(asunto, (clave) => clasesApi.reservar(sesion.claseId, { fecha: sesion.fecha, socioId: elegido.id }, clave)))) setElegido(null);
  };

  return (
    <Dialogo titulo={sesion.nombre} detalle={`${nombreDia(sesion.fecha)} ${fechaDia(sesion.fecha)}, ${sesion.hora}. ${reservas.length} de ${sesion.cupo} lugares apartados.`} onCerrar={onCerrar}>
      {carga.estado === 'cargando' && <p className="pantalla-nota" role="status">Cargando la lista…</p>}
      {carga.estado === 'error' && <ErrorCarga titulo="No se pudo cargar la lista" detalle={carga.detalle} onReintentar={carga.reintentar} />}
      {carga.estado === 'listo' && (
        <>
          {reservas.length ? (
            <ul className="max-h-[40dvh] divide-y divide-[var(--sp-linea)] overflow-y-auto">
              {reservas.map((reserva) => (
                <li key={reserva.id} className="flex flex-wrap items-center gap-2 py-2">
                  <span className="min-w-0 flex-1 basis-full break-words font-semibold sm:basis-24">{reserva.socio}</span>
                  <Boton icono={Check} disabled={enviando} aria-label={`${reserva.socio} vino`} aria-pressed={reserva.asistio === true} className={reserva.asistio === true ? 'pantalla-boton--principal' : ''} onClick={() => hacer(() => clasesApi.asistencia(reserva.id, true))}>Vino</Boton>
                  <Boton disabled={enviando} aria-label={`${reserva.socio} no vino`} aria-pressed={reserva.asistio === false} className={reserva.asistio === false ? 'pantalla-boton--principal' : ''} onClick={() => hacer(() => clasesApi.asistencia(reserva.id, false))}>No vino</Boton>
                  <Boton icono={X} disabled={enviando} className="pantalla-boton--icono" aria-label={`Quitar a ${reserva.socio} de la clase`} onClick={() => hacer(() => clasesApi.soltar(reserva.id))} />
                </li>
              ))}
            </ul>
          ) : <p className="pantalla-nota">Nadie ha apartado lugar todavía.</p>}
          {!sesion.empezo && reservas.length < sesion.cupo && (
            <div className="grid gap-3">
              <BuscadorSocio socios={socios} valorId={elegido?.id} onSeleccionar={setElegido} etiqueta="Apuntar a un socio" requerido={false} />
              {elegido && <Boton principal icono={UserPlus} disabled={enviando} onClick={apuntar}>Apuntar</Boton>}
            </div>
          )}
        </>
      )}
      {error && <Aviso tipo="error">{error}</Aviso>}
      <div className="pantalla-dialogo-pie"><Boton onClick={onCerrar}>Cerrar</Boton></div>
    </Dialogo>
  );
};

const revisar = (datos) => {
  const errores = {};
  if (!datos.nombre.trim()) errores.nombre = 'Escribe el nombre de la clase.';
  if (!datos.sucursalId) errores.sucursalId = 'Elige la sucursal.';
  if (!datos.hora) errores.hora = 'Elige la hora.';
  const cupo = Number(datos.cupo);
  if (!Number.isInteger(cupo) || cupo < 1 || cupo > 500) errores.cupo = 'Entre 1 y 500 personas.';
  const minutos = Number(datos.minutos);
  if (!Number.isInteger(minutos) || minutos < 10 || minutos > 300) errores.minutos = 'Entre 10 y 300 minutos.';
  return errores;
};

const FormularioClase = ({ clase, onVolver, onHecho }) => {
  const nueva = !clase.claseId;
  const [datos, setDatos] = useState({
    nombre: clase.nombre ?? '', descripcion: clase.descripcion ?? '', instructor: clase.instructor ?? '', sucursalId: clase.sucursalId ?? '',
    diaSemana: String(clase.diaSemana ?? 1), hora: clase.hora ?? '', minutos: String(clase.minutos ?? 60), cupo: String(clase.cupo ?? ''),
  });
  const [sucursales, setSucursales] = useState([]);
  const [errores, setErrores] = useState({});
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [quitando, setQuitando] = useState(false);
  const formularioRef = useRef(null);
  const enviar = useEnvios('clase-nueva');

  useEffect(() => {
    sucursalesApi.listar().then((lista) => {
      setSucursales(lista);
      if (lista.length === 1) setDatos((actual) => ({ ...actual, sucursalId: actual.sucursalId || lista[0].id }));
    }).catch(() => setError('No se pudieron cargar las sucursales. Vuelve a abrir esta pantalla.'));
  }, []);

  const campo = (nombre) => ({
    value: datos[nombre], error: errores[nombre],
    onChange: (evento) => { setDatos({ ...datos, [nombre]: evento.target.value }); setErrores({ ...errores, [nombre]: undefined }); },
  });

  const guardar = async (evento) => {
    evento.preventDefault();
    if (enviando) return;
    const encontrados = revisar(datos);
    setErrores(encontrados);
    if (Object.keys(encontrados).length) {
      enfocarPrimerError(formularioRef.current);
      return;
    }
    const limpio = {
      nombre: datos.nombre.trim(), descripcion: datos.descripcion.trim() || null, instructor: datos.instructor.trim() || null,
      sucursalId: datos.sucursalId, diaSemana: Number(datos.diaSemana), hora: datos.hora, minutos: Number(datos.minutos), cupo: Number(datos.cupo),
    };
    setEnviando(true);
    setError('');
    try {
      if (nueva) await enviar('clase', (clave) => clasesApi.crear(limpio, clave));
      else await clasesApi.cambiar(clase.claseId, limpio);
      await onHecho(nueva ? 'Clase creada. Se repite cada semana.' : 'Clase guardada.');
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar la clase.');
      setEnviando(false);
    }
  };

  return (
    <div ref={formularioRef}>
      <Formulario
        titulo={nueva ? 'Nueva clase' : `Editar ${clase.nombre}`}
        detalle="Se repite todas las semanas el mismo día y a la misma hora."
        volver="Clases"
        onVolver={onVolver}
        onSubmit={guardar}
        pie={(
          <>
            {error && <Aviso tipo="error">{error}</Aviso>}
            {!nueva && <Boton peligro icono={Trash2} onClick={() => setQuitando(true)}>Quitar clase</Boton>}
            <Boton principal type="submit" disabled={enviando}>{enviando ? 'Guardando…' : 'Guardar clase'}</Boton>
          </>
        )}
      >
        <Seccion titulo="Qué clase es">
          <Campo etiqueta="Nombre" maxLength={80} placeholder="Ej. Yoga" {...campo('nombre')} />
          <Campo etiqueta="Quién la da" opcional maxLength={120} {...campo('instructor')} />
          <Campo etiqueta="Descripción" opcional ancho como="textarea" rows={2} maxLength={300} {...campo('descripcion')} />
        </Seccion>
        <Seccion titulo="Cuándo y dónde">
          <Campo etiqueta="Día" como="select" {...campo('diaSemana')}>
            {DIAS.map((dia, i) => <option key={dia} value={i + 1}>{dia}</option>)}
          </Campo>
          <Campo etiqueta="Hora" type="time" {...campo('hora')} />
          <Campo etiqueta="Duración en minutos" type="number" inputMode="numeric" min={10} max={300} {...campo('minutos')} />
          <Campo etiqueta="Cupo" type="number" inputMode="numeric" min={1} max={500} ayuda="Cuántos socios caben." {...campo('cupo')} />
          <Campo etiqueta="Sucursal" como="select" {...campo('sucursalId')}>
            <option value="">Elige una</option>
            {sucursales.map(({ id, nombre }) => <option key={id} value={id}>{nombre}</option>)}
          </Campo>
        </Seccion>
      </Formulario>
      {quitando && (
        <DialogoConfirmar
          titulo={`¿Quitar ${clase.nombre}?`}
          mensaje="Deja de salir en la app y se sueltan los lugares apartados. Avísales antes a los socios que ya apartaron."
          textoConfirmar="Quitar clase"
          onConfirmar={async () => { await clasesApi.quitar(clase.claseId); await onHecho('Clase quitada.'); }}
          onCancelar={() => setQuitando(false)}
        />
      )}
    </div>
  );
};

export default Clases;
