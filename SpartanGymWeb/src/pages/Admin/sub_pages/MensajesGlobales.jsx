import { useEffect, useState } from 'react';
import { MessageSquarePlus, Send } from 'lucide-react';
import {
  Aviso, Boton, Buscar, Campo, Encabezado, enfocarPrimerError, Filtros, Formulario, Pantalla, Seccion, Tabla,
} from '../../../components/pantalla/Pantalla';
import { notificacionesApi } from '../../../services/api';
import { normalizar } from '../../../utils/busquedaEjercicios';
import { textoVisible } from '../../../utils/textos';

const CATEGORIAS = ['General', 'Promocion', 'Pagos', 'Membresias', 'Emergencia'];
const MENSAJE_VACIO = { titulo: '', mensaje: '', tipo: 'General' };

const formatearFecha = (valor) => {
  const fecha = new Date(valor || '');
  if (Number.isNaN(fecha.getTime())) return 'Sin fecha';
  return fecha.toLocaleString('es-NI', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const revisar = (datos) => {
  const errores = {};
  if (!datos.titulo.trim()) errores.titulo = 'Escribe el asunto.';
  if (!datos.mensaje.trim()) errores.mensaje = 'Escribe el mensaje.';
  return errores;
};

const COLUMNAS = [
  { id: 'mensaje', titulo: 'Mensaje', principal: true, celda: (m) => <><strong>{m.titulo}</strong><span className="whitespace-pre-line">{m.mensaje}</span></> },
  { id: 'categoria', titulo: 'Categoría', celda: (m) => textoVisible(m.tipo) },
  { id: 'fecha', titulo: 'Enviado', celda: (m) => formatearFecha(m.fechaCreacion) },
];

const MensajesGlobales = () => {
  const [historial, setHistorial] = useState([]);
  const [cargando, setCargando] = useState(true);
  const [mensaje, setMensaje] = useState(null);
  const [formulario, setFormulario] = useState(MENSAJE_VACIO);
  const [escribiendo, setEscribiendo] = useState(false);
  const [consulta, setConsulta] = useState('');
  const [categoria, setCategoria] = useState('');

  const cargar = async () => setHistorial(await notificacionesApi.listarGlobales());

  useEffect(() => {
    Promise.resolve()
      .then(cargar)
      .catch(() => setMensaje({ tipo: 'error', texto: 'No se pudieron cargar los mensajes. Revisa tu conexión y recarga la página.' }))
      .finally(() => setCargando(false));
  }, []);

  if (escribiendo) {
    return (
      <NuevoMensaje
        formulario={formulario}
        onCambio={setFormulario}
        onVolver={() => setEscribiendo(false)}
        onEnviado={async () => {
          setEscribiendo(false);
          setFormulario(MENSAJE_VACIO);
          setMensaje({ tipo: 'exito', texto: 'Mensaje publicado.' });
          await cargar().catch(() => setMensaje({ tipo: 'error', texto: 'Mensaje publicado, pero no se pudo actualizar la lista. Recarga la página.' }));
        }}
      />
    );
  }

  const palabras = normalizar(consulta).split(' ').filter(Boolean);
  const filtrados = historial.filter((m) => (!categoria || m.tipo === categoria)
    && palabras.every((p) => normalizar(`${m.titulo} ${m.mensaje}`).includes(p)));

  return (
    <Pantalla>
      <Encabezado titulo="Mensajes enviados" detalle="Avisos para todos los usuarios activos.">
        <Boton principal icono={MessageSquarePlus} onClick={() => { setMensaje(null); setEscribiendo(true); }}>Nuevo mensaje</Boton>
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}
      {historial.length > 0 && (
        <Filtros>
          <Buscar etiqueta="Buscar en los mensajes" valor={consulta} onCambio={setConsulta} />
          <select aria-label="Filtrar por categoría" value={categoria} onChange={(e) => setCategoria(e.target.value)}>
            <option value="">Todas las categorías</option>
            {CATEGORIAS.map((c) => <option key={c} value={c}>{textoVisible(c)} ({historial.filter((m) => m.tipo === c).length})</option>)}
          </select>
        </Filtros>
      )}
      <section className="pantalla-panel" aria-label="Lista de mensajes">
        {cargando ? <p role="status" className="pantalla-vacio">Cargando mensajes…</p>
          : !historial.length ? <p className="pantalla-vacio">Aún no hay mensajes enviados.</p>
            : !filtrados.length ? <p className="pantalla-vacio">Ningún mensaje coincide con la búsqueda.</p>
              : <Tabla etiqueta="Mensajes enviados" columnas={COLUMNAS} filas={filtrados} />}
      </section>
    </Pantalla>
  );
};

const NuevoMensaje = ({ formulario, onCambio, onVolver, onEnviado }) => {
  const [intento, setIntento] = useState(false);
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');
  const errores = intento ? revisar(formulario) : {};
  const cambiar = (cambios) => { onCambio((actual) => ({ ...actual, ...cambios })); setError(''); };

  const enviar = async (evento) => {
    evento.preventDefault();
    if (enviando) return;
    setIntento(true);
    if (Object.keys(revisar(formulario)).length) {
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setEnviando(true);
    setError('');
    try {
      await notificacionesApi.crearGlobal({ tipo: formulario.tipo, titulo: formulario.titulo.trim(), mensaje: formulario.mensaje.trim() });
      await onEnviado();
    } catch (fallo) {
      setError(fallo.message || 'No se pudo enviar el mensaje. Inténtalo de nuevo.');
      setEnviando(false);
    }
  };

  return (
    <Formulario
      titulo="Nuevo mensaje"
      volver="Volver a mensajes"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          {error ? <Aviso tipo="error">{error}</Aviso> : <p className="pantalla-nota">Lo reciben todos los usuarios activos con acceso y correo registrado.</p>}
          <Boton type="submit" principal icono={Send} disabled={enviando}>{enviando ? 'Enviando…' : 'Enviar a todos'}</Boton>
        </>
      )}
    >
      <Seccion titulo="Qué quieres decir">
        <Campo id="mensaje-titulo" etiqueta="Asunto" required maxLength={120} placeholder="Ej. Horario especial de esta semana" value={formulario.titulo} error={errores.titulo} onChange={(e) => cambiar({ titulo: e.target.value })} />
        <Campo id="mensaje-tipo" etiqueta="Categoría" como="select" value={formulario.tipo} onChange={(e) => cambiar({ tipo: e.target.value })}>
          {CATEGORIAS.map((c) => <option key={c} value={c}>{textoVisible(c)}</option>)}
        </Campo>
        <Campo ancho id="mensaje-texto" etiqueta="Mensaje" como="textarea" required rows={6} maxLength={500} value={formulario.mensaje} error={errores.mensaje} ayuda={`${formulario.mensaje.length} de 500 letras`} onChange={(e) => cambiar({ mensaje: e.target.value })} />
      </Seccion>
    </Formulario>
  );
};

export default MensajesGlobales;
