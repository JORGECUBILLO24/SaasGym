import { useCallback, useState } from 'react';
import { Building2, Plus, Star, Trash2 } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import {
  Aviso, Boton, Buscar, Campo, Encabezado, enfocarPrimerError, Estado, Filtros, Formulario, Pantalla, Seccion,
} from '../../../components/pantalla/Pantalla';
import { Lista } from '../../../components/pantalla/Estados';
import { CampoHora } from '../../../components/SelectorFechaHora';
import { SelectorDias } from '../../../components/SelectorHorario';
import { sucursalesApi } from '../../../services/api';
import { normalizar } from '../../../utils/busquedaEjercicios';
import { diasDesdeApi, textoDias, TODOS_LOS_DIAS } from '../../../utils/horario';
import { useCarga } from '../../../utils/useCarga';

const SUCURSAL_VACIA = {
  nombreSucursal: '',
  ubicacion: '',
  telefono: '',
  capacidad: '',
  horarioApertura: '05:00 AM',
  horarioCierre: '10:00 PM',
  diasAtencion: TODOS_LOS_DIAS,
  estado: 'Operativa',
  principal: false,
};

const revisar = (datos) => {
  const errores = {};
  if (!datos.nombreSucursal.trim()) errores.nombreSucursal = 'Escribe el nombre de la sucursal.';
  if (!datos.ubicacion.trim()) errores.ubicacion = 'Escribe la dirección.';
  if (!(Number(datos.capacidad) > 0)) errores.capacidad = 'Escribe cuántas personas caben.';
  if (!datos.diasAtencion.length) errores.diasAtencion = 'Elige al menos un día.';
  return errores;
};

const Sucursales = () => {
  const [sucursales, setSucursales] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [formulario, setFormulario] = useState(SUCURSAL_VACIA);
  const [creando, setCreando] = useState(false);
  const [porEliminar, setPorEliminar] = useState(null);
  const [consulta, setConsulta] = useState('');

  const cargar = useCallback(async () => setSucursales(await sucursalesApi.listar()), []);
  const carga = useCarga(cargar);
  const recargar = (texto) => {
    setMensaje({ tipo: 'exito', texto });
    return carga.recargar();
  };

  const marcarPrincipal = async (sucursal) => {
    setMensaje(null);
    try {
      await sucursalesApi.marcarPrincipal(sucursal.id);
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo marcar la sucursal como principal.' });
      return;
    }
    await recargar(`${sucursal.nombre} es ahora la sucursal principal.`);
  };

  if (creando) {
    return (
      <NuevaSucursal
        formulario={formulario}
        onCambio={setFormulario}
        onVolver={() => setCreando(false)}
        onGuardada={async () => {
          setCreando(false);
          setFormulario(SUCURSAL_VACIA);
          await recargar(`Sucursal ${formulario.nombreSucursal.trim()} guardada.`);
        }}
      />
    );
  }

  const sinDatos = carga.estado === 'listo' && !sucursales.length;
  const abrir = () => { setMensaje(null); setCreando(true); };
  const palabras = normalizar(consulta).split(' ').filter(Boolean);
  const filtradas = sucursales.filter((s) => palabras.every((p) => normalizar(`${s.nombre} ${s.ubicacion || ''}`).includes(p)));

  const columnas = [
    {
      id: 'sucursal',
      titulo: 'Sucursal',
      principal: true,
      ancho: '30%',
      celda: (s) => <><strong>{s.nombre}</strong><small>{[s.principal && 'Principal', s.ubicacion].filter(Boolean).join(' · ')}</small></>,
    },
    {
      id: 'horario',
      titulo: 'Horario',
      ancho: '16%',
      silueta: 'doble',
      celda: (s) => <><span>{textoDias(diasDesdeApi(s.diasAtencion))}</span><small>{s.horarioApertura} a {s.horarioCierre}</small></>,
    },
    { id: 'aforo', titulo: 'Aforo', ancho: '7%', celda: (s) => s.capacidad },
    { id: 'telefono', titulo: 'Teléfono', ancho: '14%', celda: (s) => s.telefono || 'Sin teléfono' },
    { id: 'estado', titulo: 'Estado', ancho: '11%', silueta: 'etiqueta', celda: (s) => <Estado>{s.estado}</Estado> },
    {
      id: 'acciones',
      titulo: 'Acciones',
      silueta: 'boton',
      // La principal no se borra: primero hay que marcar otra (la API también lo impide).
      celda: (s) => (s.principal ? <span className="pantalla-nota">Es la principal</span> : (
        <div className="pantalla-acciones">
          <Boton icono={Star} aria-label={`Hacer principal ${s.nombre}`} onClick={() => marcarPrincipal(s)}>Hacer principal</Boton>
          <Boton icono={Trash2} className="pantalla-boton--icono" aria-label={`Eliminar ${s.nombre}`} onClick={() => { setMensaje(null); setPorEliminar(s); }} />
        </div>
      )),
    },
  ];

  return (
    <Pantalla>
      <Encabezado titulo="Sucursales" detalle="Dónde está cada una, cuándo abre y cuántas personas caben.">
        {!sinDatos && <Boton principal icono={Plus} disabled={carga.estado !== 'listo'} onClick={abrir}>Nueva sucursal</Boton>}
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}
      {(carga.estado === 'cargando' || sucursales.length > 0) && (
        <Filtros><Buscar etiqueta="Buscar por nombre o dirección" valor={consulta} onCambio={setConsulta} /></Filtros>
      )}
      <Lista
        carga={carga}
        nombre="sucursales"
        etiqueta="Sucursales"
        columnas={columnas}
        filas={filtradas}
        total={sucursales.length}
        vacio={{
          icono: Building2,
          titulo: 'Todavía no hay sucursales',
          detalle: 'Aquí verás cada sede con su dirección, su horario y cuántas personas caben.',
          accion: <Boton principal icono={Plus} onClick={abrir}>Crear la primera sucursal</Boton>,
        }}
        onQuitarFiltros={() => setConsulta('')}
      />

      {porEliminar && (
        <DialogoConfirmar
          titulo={`¿Eliminar ${porEliminar.nombre}?`}
          mensaje="Dejará de aparecer en la web y en la app."
          textoConfirmar="Eliminar"
          onConfirmar={async () => {
            await sucursalesApi.eliminar(porEliminar.id);
            await recargar(`Sucursal ${porEliminar.nombre} eliminada.`);
            setPorEliminar(null);
          }}
          onCancelar={() => setPorEliminar(null)}
        />
      )}
    </Pantalla>
  );
};

const NuevaSucursal = ({ formulario, onCambio, onVolver, onGuardada }) => {
  const [intento, setIntento] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const errores = intento ? revisar(formulario) : {};
  const cambiar = (name, value) => { onCambio((actual) => ({ ...actual, [name]: value })); setError(''); };
  const campo = (name, id) => ({
    id: `sucursal-${id}`, name, value: formulario[name], error: errores[name], onChange: (e) => cambiar(name, e.target.value),
  });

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
    try {
      await sucursalesApi.crear({
        nombre: formulario.nombreSucursal,
        ubicacion: formulario.ubicacion,
        telefono: formulario.telefono,
        capacidad: Number(formulario.capacidad),
        horarioApertura: formulario.horarioApertura,
        horarioCierre: formulario.horarioCierre,
        diasAtencion: formulario.diasAtencion,
        estado: formulario.estado,
        principal: formulario.principal,
      });
      await onGuardada();
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar la sucursal.');
      setGuardando(false);
    }
  };

  return (
    <Formulario
      titulo="Nueva sucursal"
      volver="Volver a sucursales"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          {error && <Aviso tipo="error">{error}</Aviso>}
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Guardando…' : 'Guardar sucursal'}</Boton>
        </>
      )}
    >
      <Seccion titulo="Datos de la sucursal">
        <Campo etiqueta="Nombre de la sucursal" placeholder="Ej. Sucursal Norte" {...campo('nombreSucursal', 'nombre')} />
        <Campo etiqueta="Teléfono de contacto" opcional type="tel" {...campo('telefono', 'telefono')} />
        <Campo ancho etiqueta="Dirección / Ubicación" {...campo('ubicacion', 'ubicacion')} />
        <Campo etiqueta="Capacidad máxima (aforo)" type="number" min="1" inputMode="numeric" ayuda="Cuántas personas caben a la vez." {...campo('capacidad', 'capacidad')} />
      </Seccion>
      <Seccion titulo="Horario">
        <div className="es-ancho" data-error={errores.diasAtencion ? '' : undefined}>
          <SelectorDias value={formulario.diasAtencion} onChange={(dias) => cambiar('diasAtencion', dias)} error={formulario.diasAtencion.length ? '' : 'Elige al menos un día.'} />
        </div>
        <CampoHora formato12 id="sucursal-apertura" etiqueta="Hora de apertura" value={formulario.horarioApertura} onChange={(hora) => cambiar('horarioApertura', hora)} />
        <CampoHora formato12 id="sucursal-cierre" etiqueta="Hora de cierre" value={formulario.horarioCierre} onChange={(hora) => cambiar('horarioCierre', hora)} />
      </Seccion>
      <Seccion titulo="Estado">
        <Campo etiqueta="Estado inicial" como="select" {...campo('estado', 'estado')}>
          <option value="Operativa">Operativa (activa)</option>
          <option value="Mantenimiento">En mantenimiento</option>
          <option value="Próximamente">Próxima apertura</option>
        </Campo>
        <label className="pantalla-casilla es-ancho">
          <input type="checkbox" name="principal" checked={formulario.principal} onChange={(e) => cambiar('principal', e.target.checked)} />
          <span>Marcar como sucursal principal<small>Aparece primero en las opciones. Solo puede haber una por gimnasio.</small></span>
        </label>
      </Seccion>
    </Formulario>
  );
};

export default Sucursales;
