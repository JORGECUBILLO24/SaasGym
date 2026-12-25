import { useEffect, useId, useState } from 'react';
import { AlertCircle, History, IdCard, Mail, MapPin, Phone, Save, User, X } from 'lucide-react';
import { personalApi, sociosApi, sucursalesApi } from '../services/api';
import { useFocoDialogo } from '../utils/useFocoDialogo';

const datosDe = (socio) => ({
  nombres: socio.nombres || '',
  apellidos: socio.apellidos || '',
  email: socio.email || '',
  telefono: socio.telefono || '',
  direccion: socio.direccion || '',
  cedula: socio.cedula || '',
});

const formatoFecha = new Intl.DateTimeFormat('es', { dateStyle: 'medium', timeStyle: 'short' });

const formatearCambio = (fecha) => {
  const valor = new Date(fecha);
  return Number.isNaN(valor.getTime()) ? '' : formatoFecha.format(valor);
};

/** Qué quedó guardado y qué no: son tres llamadas y cualquiera puede fallar después de la primera. */
const mensajeDeFallo = (error, paso, cambioDeSede, sinEntrenadorAnterior) => {
  const motivo = error?.message || 'No se pudieron guardar los cambios.';
  if (paso === 'datos') return motivo;
  // Sin respuesta no se sabe si el cambio entró.
  const sinRespuesta = error?.sinRespuesta || [502, 503, 504].includes(error?.status);
  if (paso === 'sucursal') {
    return `Se guardaron los datos del socio. ${sinRespuesta
      ? 'No hubo respuesta al cambiar la sucursal: revisa la ficha antes de repetirlo.'
      : `No se cambió la sucursal ni el entrenador: ${motivo}`}`;
  }
  const guardado = cambioDeSede ? 'los datos y la sucursal' : 'los datos del socio';
  const anterior = sinEntrenadorAnterior ? '; el socio quedó sin su entrenador anterior' : '';
  return `Se guardaron ${guardado}${anterior}. ${sinRespuesta
    ? 'No hubo respuesta al asignar el entrenador: revisa la ficha antes de repetirlo.'
    : `No se pudo confirmar la asignación de entrenador: ${motivo}`}`;
};

/**
 * HU-08: recepción y administración corrigen los datos de contacto de un socio. Muestra quién
 * hizo los últimos cambios y cuándo (CA3). El correo es el usuario de inicio de sesión del socio.
 */
const EditarSocioModal = ({ socio, onCerrar, onGuardado, puedeCambiarSucursal = false }) => {
  const tituloId = useId();
  const [datos, setDatos] = useState(() => datosDe(socio));
  const [historial, setHistorial] = useState(null);
  const [error, setError] = useState('');
  const [guardando, setGuardando] = useState(false);
  const [entrenadores, setEntrenadores] = useState([]);
  const [entrenadorId, setEntrenadorId] = useState(socio.entrenadorAsignadoId || '');
  const [sucursales, setSucursales] = useState([]);
  const [sucursalId, setSucursalId] = useState(socio.sucursalId || '');
  const [sucursalGuardada, setSucursalGuardada] = useState(socio.sucursalId || '');
  // Lo que ya quedó en el servidor cuando un paso posterior falla.
  const [parcial, setParcial] = useState(null);

  useEffect(() => {
    let vigente = true;
    sociosApi.cambios(socio.id)
      .then((cambios) => { if (vigente) setHistorial(Array.isArray(cambios) ? cambios : []); })
      .catch(() => { if (vigente) setHistorial([]); });
    personalApi.listar()
      .then((personal) => {
        if (!vigente) return;
        setEntrenadores((Array.isArray(personal) ? personal : []).filter((persona) =>
          persona.activo !== false && persona.rol === 'ROLE_ENTRENADOR'));
      })
      .catch(() => { if (vigente) setEntrenadores([]); });
    return () => { vigente = false; };
  }, [socio.id]);

  useEffect(() => {
    if (!puedeCambiarSucursal) return undefined;
    let vigente = true;
    sucursalesApi.listar()
      .then((lista) => { if (vigente) setSucursales(Array.isArray(lista) ? lista : []); })
      .catch(() => { if (vigente) setError('No se pudieron cargar las sucursales.'); });
    return () => { vigente = false; };
  }, [puedeCambiarSucursal]);

  const cambiaSucursal = sucursalId !== sucursalGuardada;
  const opciones = entrenadores.filter((persona) => !sucursalId || !persona.sucursalId || persona.sucursalId === sucursalId);
  // Solo al cambiar de sede se suelta al entrenador que no está entre las opciones.
  const entrenadorElegido = cambiaSucursal && !opciones.some((persona) => persona.id === entrenadorId) ? '' : entrenadorId;
  const asignado = entrenadores.find((persona) => persona.id === socio.entrenadorAsignadoId);
  const pierdeEntrenador = cambiaSucursal && Boolean(asignado?.sucursalId) && asignado.sucursalId !== sucursalId;

  // Si algo quedó guardado, al cerrar la pantalla de atrás tiene que enterarse.
  const cerrar = () => (parcial ? onGuardado(parcial.socio, { cambiaCorreo: parcial.cambiaCorreo }) : onCerrar());
  const dialogoRef = useFocoDialogo(() => { if (!guardando) cerrar(); });

  const cambiaCorreo = datos.email.trim().toLowerCase() !== (socio.email || '').toLowerCase();

  const actualizar = (evento) => {
    setDatos({ ...datos, [evento.target.name]: evento.target.value });
    setError('');
  };

  const guardar = async (evento) => {
    evento.preventDefault();
    setGuardando(true);
    setError('');
    let paso = 'datos';
    let sinEntrenadorAnterior = false;
    let cambioDeSede = sucursalGuardada !== (socio.sucursalId || '');
    try {
      const actualizado = await sociosApi.actualizar(socio.id, {
        nombres: datos.nombres.trim(),
        apellidos: datos.apellidos.trim(),
        email: datos.email.trim(),
        telefono: datos.telefono.trim() || null,
        direccion: datos.direccion.trim() || null,
        cedula: datos.cedula.trim() || null,
      });
      let resultado = actualizado;
      setParcial({ socio: resultado, cambiaCorreo });
      if (cambiaSucursal) {
        paso = 'sucursal';
        resultado = { ...actualizado, ...await sociosApi.cambiarSucursal(socio.id, sucursalId, pierdeEntrenador) };
        setParcial({ socio: resultado, cambiaCorreo });
        setSucursalGuardada(sucursalId);
        setEntrenadorId(entrenadorElegido);
        cambioDeSede = true;
        sinEntrenadorAnterior = pierdeEntrenador;
      }
      paso = 'entrenador';
      await sociosApi.asignarEntrenador(socio.id, entrenadorElegido || null);
      const elegido = entrenadores.find((entrenador) => entrenador.id === entrenadorElegido);
      resultado.entrenadorAsignadoId = entrenadorElegido || null;
      resultado.entrenadorAsignado = elegido?.nombres ? `${elegido.nombres} ${elegido.apellidos || ''}`.trim() : null;
      onGuardado(resultado, { cambiaCorreo });
    } catch (errorApi) {
      setError(mensajeDeFallo(errorApi, paso, cambioDeSede, sinEntrenadorAnterior));
      setGuardando(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-black/70 px-4 py-6 backdrop-blur-sm">
      <form
        ref={dialogoRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={tituloId}
        onSubmit={guardar}
        className="w-full max-w-2xl rounded-2xl border border-white/10 bg-[#090909] p-5 shadow-2xl"
      >
        <div className="mb-5 flex items-start justify-between gap-4">
          <div>
            <p className="text-xs font-black uppercase tracking-[0.22em] text-red-400">Ficha del socio</p>
            <h3 id={tituloId} className="mt-1 text-lg font-black text-white">Editar datos</h3>
            <p className="mt-1 text-xs text-gray-500">{[socio.nombres, socio.apellidos].filter(Boolean).join(' ')}</p>
          </div>
          <button
            type="button"
            onClick={cerrar}
            disabled={guardando}
            className="rounded-lg p-2 text-gray-400 transition-colors hover:bg-white/10 hover:text-white"
            aria-label="Cerrar"
          >
            <X size={18} />
          </button>
        </div>

        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          <Campo icono={User} etiqueta="Nombres" nombre="nombres" valor={datos.nombres} onChange={actualizar} requerido maxLength={100} />
          <Campo icono={User} etiqueta="Apellidos" nombre="apellidos" valor={datos.apellidos} onChange={actualizar} requerido maxLength={100} />
          <Campo icono={Mail} etiqueta="Correo electrónico" nombre="email" type="email" valor={datos.email} onChange={actualizar} requerido maxLength={100} />
          <Campo icono={Phone} etiqueta="Teléfono" nombre="telefono" type="tel" valor={datos.telefono} onChange={actualizar} placeholder="+505 0000 0000" maxLength={20} />
          <Campo icono={IdCard} etiqueta="Cédula" nombre="cedula" valor={datos.cedula} onChange={actualizar} placeholder="001-010190-0001A" maxLength={24} />
          <Campo icono={MapPin} etiqueta="Dirección" nombre="direccion" valor={datos.direccion} onChange={actualizar} placeholder="Barrio, calle, referencia" maxLength={200} />
          {puedeCambiarSucursal && (
            <div>
              <label htmlFor="sucursal-socio" className="mb-2 block text-xs font-black uppercase tracking-widest text-gray-500">
                Sucursal
              </label>
              <select
                id="sucursal-socio"
                value={sucursalId}
                onChange={(evento) => { setSucursalId(evento.target.value); setError(''); }}
                className="campo-sistema w-full rounded-xl border border-white/10 bg-[#050505] py-3 px-4 text-sm text-white outline-none transition-all focus:border-red-600"
              >
                {!sucursalGuardada && <option value="">Sin sucursal</option>}
                {sucursales.map((sede) => <option key={sede.id} value={sede.id}>{sede.nombre}</option>)}
              </select>
            </div>
          )}
          <div>
            <label htmlFor="entrenador-asignado" className="mb-2 block text-xs font-black uppercase tracking-widest text-gray-500">
              Entrenador asignado
            </label>
            <select
              id="entrenador-asignado"
              value={entrenadorElegido}
              onChange={(evento) => setEntrenadorId(evento.target.value)}
              className="campo-sistema w-full rounded-xl border border-white/10 bg-[#050505] py-3 px-4 text-sm text-white outline-none transition-all focus:border-red-600"
            >
              <option value="">Sin entrenador asignado</option>
              {opciones.map((entrenador) => (
                <option key={entrenador.id} value={entrenador.id}>
                  {[entrenador.nombres, entrenador.apellidos].filter(Boolean).join(' ')}
                </option>
              ))}
            </select>
            <p className="mt-1 text-xs text-gray-500">Solo entrenadores activos de la sucursal del socio.</p>
          </div>
        </div>

        {pierdeEntrenador && (
          <p role="alert" className="mt-4 rounded-xl border border-[#f59e0b] bg-[#fef3c7] p-3 text-sm font-bold text-[#451a03]">
            {[asignado.nombres, asignado.apellidos].filter(Boolean).join(' ')} atiende en otra sucursal. Al guardar dejará
            de ser su entrenador y el chat entre ambos pasará a solo lectura. Los mensajes y las rutinas se conservan.
          </p>
        )}

        {cambiaCorreo && (
          <p className="mt-4 rounded-xl border border-amber-500/20 bg-amber-500/10 p-3 text-xs text-amber-200">
            El correo es el usuario del socio: al guardar se cerrarán sus sesiones y deberá entrar con el correo nuevo.
          </p>
        )}

        {error && (
          <div role="alert" className="mt-4 flex items-start gap-2 rounded-xl border border-error/30 bg-error/10 p-3 text-xs text-error">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <section className="mt-5 border-t border-white/5 pt-4" aria-label="Últimos cambios">
          <p className="mb-2 flex items-center gap-2 text-xs font-black uppercase tracking-widest text-gray-500">
            <History size={13} /> Últimos cambios
          </p>
          {historial === null && <p className="text-xs text-gray-500">Cargando historial…</p>}
          {historial?.length === 0 && <p className="text-xs text-gray-500">Sin cambios registrados.</p>}
          {historial?.length > 0 && (
            <ul className="max-h-32 space-y-1 overflow-y-auto text-xs text-gray-400">
              {historial.map((cambio) => (
                <li key={`${cambio.fecha}-${cambio.actorEmail}`}>
                  <span className="text-gray-300">{formatearCambio(cambio.fecha)}</span>
                  {' · '}{cambio.actorEmail}{' · '}{cambio.campos.join(', ')}
                </li>
              ))}
            </ul>
          )}
        </section>

        <div className="mt-5 flex flex-col gap-3 sm:flex-row sm:justify-end">
          <button
            type="button"
            onClick={cerrar}
            disabled={guardando}
            className="rounded-xl border border-white/10 px-4 py-3 text-sm font-bold text-gray-300 transition-colors hover:bg-white/10"
          >
            Cancelar
          </button>
          <button
            type="submit"
            disabled={guardando}
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-red-600 px-5 py-3 text-sm font-black text-white transition-colors hover:bg-red-700 disabled:cursor-wait disabled:opacity-70"
          >
            <Save size={16} />
            {guardando ? 'Guardando…' : !pierdeEntrenador ? 'Guardar cambios'
              : entrenadorElegido ? 'Guardar y cambiar entrenador' : 'Guardar y quitar entrenador'}
          </button>
        </div>
      </form>
    </div>
  );
};

const Campo = ({ icono: Icono, etiqueta, nombre, valor, onChange, type = 'text', requerido = false, placeholder, maxLength }) => {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="mb-2 block text-xs font-black uppercase tracking-widest text-gray-500">{etiqueta}</label>
      <span className="relative block">
        <Icono className="absolute left-4 top-3.5 text-gray-500" size={18} aria-hidden="true" />
        <input
          id={id}
          type={type}
          name={nombre}
          required={requerido}
          value={valor}
          onChange={onChange}
          placeholder={placeholder}
          maxLength={maxLength}
          className="campo-sistema w-full rounded-xl border border-white/10 bg-[#050505] py-3 pl-12 pr-4 text-sm text-white outline-none transition-all focus:border-red-600"
        />
      </span>
    </div>
  );
};

export default EditarSocioModal;
