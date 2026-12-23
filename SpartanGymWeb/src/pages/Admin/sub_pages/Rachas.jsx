import { useCallback, useState } from 'react';
import { Link } from 'react-router-dom';
import { Flame, Gift, MessageSquare, Pencil, Percent, Plus, Trash2 } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import {
  Aviso, Boton, Campo, Encabezado, enfocarPrimerError, Estado, Filtros, Formulario, Opciones, Pantalla, Seccion,
} from '../../../components/pantalla/Pantalla';
import { Lista } from '../../../components/pantalla/Estados';
import { rachasApi } from '../../../services/api';
import { useCarga } from '../../../utils/useCarga';
import './rachas.css';
import { plural } from '../../../utils/textos';

const TIPOS = [
  { valor: 'DESCUENTO', etiqueta: 'Descuento', icono: Percent, ayuda: 'Un porcentaje menos en la mensualidad u otro cobro.' },
  { valor: 'PREMIO', etiqueta: 'Premio', icono: Gift, ayuda: 'Algo que se entrega en recepción: un batido, una toalla…' },
  { valor: 'MENSAJE', etiqueta: 'Reconocimiento', icono: MessageSquare, ayuda: 'Solo un mensaje de felicitación en la app.' },
];
const tipoDe = (valor) => TIPOS.find((t) => t.valor === valor) || TIPOS[0];

const FORMULARIO_INICIAL = { dias: '15', titulo: '', descripcion: '', tipo: 'DESCUENTO', porcentaje: '10', activa: true };

/** Niveles de la llama en la app: mismos cortes que el servidor (15 y 30 días). */
const nivelDe = (dias) => (dias >= 30 ? 'Legendaria' : dias >= 15 ? 'Épica' : 'Encendida');

const enteroEntre = (valor, minimo, maximo) => Number.isInteger(Number(valor)) && Number(valor) >= minimo && Number(valor) <= maximo;

const revisar = (datos) => {
  const errores = {};
  if (!enteroEntre(datos.dias, 1, 365)) errores.dias = 'Los días de racha van de 1 a 365.';
  if (datos.tipo === 'DESCUENTO' && !enteroEntre(datos.porcentaje, 1, 100)) errores.porcentaje = 'El descuento va de 1 a 100.';
  if (!datos.titulo.trim()) errores.titulo = 'Escribe el título que verá el socio.';
  return errores;
};

/**
 * Recompensas por racha de asistencia. Son opcionales: si no hay ninguna, la app solo muestra
 * la llama. La racha la calcula el servidor con las entradas al gimnasio (QR o recepción).
 */
const Rachas = () => {
  const [lista, setLista] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [formulario, setFormulario] = useState(FORMULARIO_INICIAL);
  const [editandoId, setEditandoId] = useState(null);
  const [abierto, setAbierto] = useState(false);
  const [porEliminar, setPorEliminar] = useState(null);
  const [ver, setVer] = useState('todas');

  const cargar = useCallback(async () => setLista(await rachasApi.recompensas()), []);
  const carga = useCarga(cargar);

  const abrir = (r) => {
    // Al pasar de editar a crear, el formulario empieza limpio.
    if (r) setFormulario({ dias: String(r.dias), titulo: r.titulo, descripcion: r.descripcion || '', tipo: r.tipo, porcentaje: String(r.porcentaje ?? 10), activa: r.activa });
    else if (editandoId) setFormulario(FORMULARIO_INICIAL);
    setEditandoId(r?.id || null);
    setMensaje(null);
    setAbierto(true);
  };

  if (abierto) {
    return (
      <FormularioRecompensa
        formulario={formulario}
        onCambio={setFormulario}
        editandoId={editandoId}
        onVolver={() => setAbierto(false)}
        onGuardada={async () => {
          setAbierto(false);
          setEditandoId(null);
          setFormulario(FORMULARIO_INICIAL);
          setMensaje({ tipo: 'exito', texto: 'Recompensa guardada. Los socios la verán en Progreso de la app.' });
          await carga.recargar();
        }}
      />
    );
  }

  const sinDatos = carga.estado === 'listo' && !lista.length;
  const visibles = lista.filter((r) => ver === 'todas' || r.activa === (ver === 'activas'));
  const columnas = [
    {
      id: 'recompensa',
      titulo: 'Recompensa',
      principal: true,
      ancho: '32%',
      celda: (r) => <><strong>{r.titulo}</strong>{r.descripcion && <small>{r.descripcion}</small>}</>,
    },
    {
      id: 'racha',
      titulo: 'Racha',
      ancho: '16%',
      silueta: 'doble',
      celda: (r) => <><span className="racha-dias"><Flame size={18} aria-hidden="true" /> {plural(r.dias, 'día', 'días')}</span><small>Llama {nivelDe(r.dias)}</small></>,
    },
    { id: 'tipo', titulo: 'Tipo', ancho: '18%', celda: (r) => `${tipoDe(r.tipo).etiqueta}${r.tipo === 'DESCUENTO' ? ` del ${r.porcentaje} %` : ''}` },
    { id: 'estado', titulo: 'Estado', ancho: '12%', silueta: 'etiqueta', celda: (r) => <Estado>{r.activa ? 'Activa' : 'Inactiva'}</Estado> },
    {
      id: 'acciones',
      titulo: 'Acciones',
      silueta: 'boton',
      celda: (r) => (
        <div className="pantalla-acciones">
          <Boton icono={Pencil} aria-label={`Editar recompensa de ${plural(r.dias, 'día', 'días')}`} onClick={() => abrir(r)}>Editar</Boton>
          <Boton icono={Trash2} className="pantalla-boton--icono" aria-label={`Eliminar recompensa de ${plural(r.dias, 'día', 'días')}`} onClick={() => { setMensaje(null); setPorEliminar(r); }} />
        </div>
      ),
    },
  ];

  return (
    <Pantalla>
      <Encabezado titulo="Recompensas por racha" detalle="Premia a quien viene seguido. Es opcional: sin recompensas, la app solo muestra la llama.">
        {!sinDatos && <Boton principal icono={Plus} disabled={carga.estado !== 'listo'} onClick={() => abrir()}>Nueva recompensa</Boton>}
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}
      {(carga.estado === 'cargando' || lista.length > 0) && (
        <Filtros>
          <Opciones etiqueta="Estado" valor={ver} onCambio={setVer}
            opciones={[{ valor: 'todas', etiqueta: 'Todas' }, { valor: 'activas', etiqueta: 'Activas' }, { valor: 'inactivas', etiqueta: 'Inactivas' }]} />
        </Filtros>
      )}
      <Lista
        carga={carga}
        nombre="recompensas"
        etiqueta="Recompensas"
        columnas={columnas}
        filas={visibles}
        total={lista.length}
        vacio={{
          icono: Gift,
          titulo: 'Todavía no hay recompensas',
          detalle: 'Aquí van los descuentos, premios o felicitaciones que se ganan por venir seguido.',
          accion: <Boton principal icono={Plus} onClick={() => abrir()}>Crear la primera recompensa</Boton>,
        }}
        onQuitarFiltros={() => setVer('todas')}
      />
      <section className="pantalla-panel" aria-labelledby="racha-reglas">
        <h3 id="racha-reglas">Cómo se cuenta la racha</h3>
        <ul className="racha-reglas">
          <li>Suma los días que el socio entra al gimnasio.</li>
          <li>Se gana con una semana de ir (7 días) y se pierde con 3 faltas en un mismo mes.</li>
          <li>Los días que el gimnasio no abre no cuentan como falta. <Link to="/admin/configuracion/horario">Abrir horario</Link></li>
        </ul>
      </section>

      {porEliminar && (
        <DialogoConfirmar
          titulo="¿Eliminar la recompensa?"
          mensaje={`«${porEliminar.titulo}» (${plural(porEliminar.dias, 'día', 'días')}) dejará de verse en la app. Si solo quieres pausarla, mejor desactívala.`}
          textoConfirmar="Eliminar"
          onConfirmar={async () => {
            await rachasApi.eliminar(porEliminar.id);
            setMensaje({ tipo: 'exito', texto: `Recompensa de ${plural(porEliminar.dias, 'día', 'días')} eliminada.` });
            await carga.recargar();
            setPorEliminar(null);
          }}
          onCancelar={() => setPorEliminar(null)}
        />
      )}
    </Pantalla>
  );
};

const FormularioRecompensa = ({ formulario, onCambio, editandoId, onVolver, onGuardada }) => {
  const [intento, setIntento] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const errores = intento ? revisar(formulario) : {};
  const cambiar = (cambios) => { onCambio((actual) => ({ ...actual, ...cambios })); setError(''); };

  const enviar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setIntento(true);
    if (Object.keys(revisar(formulario)).length) {
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setGuardando(true);
    setError('');
    const datos = {
      dias: Number(formulario.dias),
      titulo: formulario.titulo.trim(),
      descripcion: formulario.descripcion.trim() || null,
      tipo: formulario.tipo,
      porcentaje: formulario.tipo === 'DESCUENTO' ? Number(formulario.porcentaje) : null,
      activa: formulario.activa,
    };
    try {
      if (editandoId) await rachasApi.actualizar(editandoId, datos);
      else await rachasApi.crear(datos);
      await onGuardada();
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar la recompensa.');
      setGuardando(false);
    }
  };

  return (
    <Formulario
      titulo={editandoId ? 'Editar recompensa' : 'Nueva recompensa'}
      volver="Volver a recompensas"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          {error && <Aviso tipo="error">{error}</Aviso>}
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Guardando…' : editandoId ? 'Guardar cambios' : 'Guardar recompensa'}</Boton>
        </>
      )}
    >
      <Seccion titulo="Cuándo se gana">
        <Campo etiqueta="Días de racha" type="number" min="1" max="365" inputMode="numeric" value={formulario.dias} error={errores.dias}
          ayuda={`La app muestra la llama ${nivelDe(Number(formulario.dias) || 0)}.`} onChange={(e) => cambiar({ dias: e.target.value })} />
      </Seccion>
      <Seccion titulo="Qué recibe el socio">
        <div className="es-ancho">
          <Opciones etiqueta="Tipo" visible opciones={TIPOS} valor={formulario.tipo} onCambio={(tipo) => cambiar({ tipo })} />
          <p className="pantalla-ayuda">{tipoDe(formulario.tipo).ayuda}</p>
        </div>
        {formulario.tipo === 'DESCUENTO' && (
          <Campo etiqueta="Descuento (%)" type="number" min="1" max="100" inputMode="numeric" value={formulario.porcentaje} error={errores.porcentaje} onChange={(e) => cambiar({ porcentaje: e.target.value })} />
        )}
        <Campo etiqueta="Título que verá el socio" maxLength={80} placeholder="Ej. 10 % en tu mensualidad" value={formulario.titulo} error={errores.titulo} onChange={(e) => cambiar({ titulo: e.target.value })} />
        <Campo ancho opcional etiqueta="Detalle" como="textarea" rows={2} maxLength={300} placeholder="Ej. Se aplica en tu próxima renovación. Reclámalo en recepción." value={formulario.descripcion} onChange={(e) => cambiar({ descripcion: e.target.value })} />
        <label className="pantalla-casilla es-ancho">
          <input type="checkbox" checked={formulario.activa} onChange={(e) => cambiar({ activa: e.target.checked })} />
          <span>Activa<small>Los socios la ven en la app.</small></span>
        </label>
      </Seccion>
    </Formulario>
  );
};

export default Rachas;
