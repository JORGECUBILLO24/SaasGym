import { useCallback, useState } from 'react';
import { Camera, CreditCard, ImagePlus, Pencil, Plus, Salad, Trash2 } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import {
  Aviso, Boton, Campo, Encabezado, enfocarPrimerError, Formulario, Pantalla, Seccion,
} from '../../../components/pantalla/Pantalla';
import { Lista } from '../../../components/pantalla/Estados';
import { membresiasApi } from '../../../services/api';
import { formatearMoneda, MONEDAS_DISPONIBLES, useConfiguracionApp } from '../../../utils/configuracionApp';
import { prepararImagen } from '../../../utils/imagen';
import { plural } from '../../../utils/textos';
import { useCarga } from '../../../utils/useCarga';
import './membresias.css';

const FORMULARIO_INICIAL = { nombre: '', precio: '', duracionDias: '30', beneficios: '', incluyeComidas: false, incluyeFotoFisico: false };

/** Lo que un plan abre en la app del socio. Sin marcarlo, ahí sale con candado. */
const FUNCIONES = [
  { campo: 'incluyeComidas', icono: Salad, nombre: 'Comidas', detalle: 'Fotografía lo que come y lleva sus calorías.' },
  { campo: 'incluyeFotoFisico', icono: Camera, nombre: 'Foto del estado físico', detalle: 'Analiza su cuerpo con una foto. Con sus medidas lo puede usar cualquiera.' },
];

const precioDe = (texto) => String(texto).trim().replace(',', '.');

const revisar = (datos) => {
  const errores = {};
  if (!datos.nombre.trim()) errores.nombre = 'Escribe el nombre del plan.';
  if (!/^\d+(?:\.\d{1,2})?$/.test(precioDe(datos.precio))) errores.precio = 'Escribe un precio válido, por ejemplo 30.50.';
  const dias = Number(datos.duracionDias);
  if (!Number.isSafeInteger(dias) || dias < 1) errores.duracionDias = 'Escribe la duración en días, desde 1.';
  return errores;
};

/** Los planes del gimnasio: cuánto cuestan, cuánto duran y qué abren en la app. */
const Membresias = () => {
  const [planes, setPlanes] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [editando, setEditando] = useState(null);
  const [porEliminar, setPorEliminar] = useState(null);
  const [imagenGuardando, setImagenGuardando] = useState(null);
  const configuracion = useConfiguracionApp();
  const cargar = useCallback(async () => setPlanes(await membresiasApi.tipos()), []);
  const carga = useCarga(cargar);

  if (editando) {
    return (
      <FormularioPlan
        plan={editando}
        moneda={(MONEDAS_DISPONIBLES.find((m) => m.codigo === configuracion.currency) || MONEDAS_DISPONIBLES[1]).simbolo}
        onVolver={() => setEditando(null)}
        onGuardado={async (nombre) => {
          setEditando(null);
          setMensaje({ tipo: 'exito', texto: `Plan «${nombre}» guardado. Ya se ve en recepción y en la app.` });
          await carga.recargar();
        }}
      />
    );
  }

  const cambiarImagen = async (id, archivo) => {
    if (!archivo) return;
    setMensaje(null);
    setImagenGuardando(id);
    try {
      if (!['image/jpeg', 'image/png', 'image/webp'].includes(archivo.type)) throw new Error('Usa una imagen PNG, JPG o WebP.');
      await membresiasApi.actualizarImagen(id, await prepararImagen(archivo, { maxLado: 900, calidad: 0.8 }));
      setMensaje({ tipo: 'exito', texto: 'Imagen reemplazada. La app móvil mostrará la nueva imagen.' });
      await carga.recargar();
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo actualizar la imagen.' });
    } finally {
      setImagenGuardando(null);
    }
  };

  const abrir = (plan) => { setMensaje(null); setEditando(plan); };
  const columnas = [
    {
      id: 'plan',
      titulo: 'Plan',
      principal: true,
      ancho: '32%',
      silueta: 'foto',
      celda: (p) => (
        <div className="plan-celda">
          <span className="plan-imagen">{p.imagenUrl ? <img src={p.imagenUrl} alt="" loading="lazy" decoding="async" /> : <CreditCard size={20} aria-hidden="true" />}</span>
          <div>
            <strong>{p.nombre}</strong>
            <small>{p.beneficios?.split(/\r?\n/).find((linea) => linea.trim()) || 'Sin beneficios escritos'}</small>
          </div>
        </div>
      ),
    },
    { id: 'precio', titulo: 'Precio', celda: (p) => <strong className="plan-precio">{formatearMoneda(p.precio, configuracion.currency)}</strong> },
    { id: 'duracion', titulo: 'Duración', celda: (p) => plural(p.duracionDias, 'día', 'días') },
    {
      id: 'app',
      titulo: 'Abre en la app',
      celda: (p) => FUNCIONES.filter(({ campo }) => p[campo]).map(({ nombre }) => nombre).join(' y ') || <span className="pantalla-nota">Solo lo básico</span>,
    },
    {
      id: 'acciones',
      titulo: 'Acciones',
      silueta: 'boton-ancho',
      celda: (p) => (
        <div className="pantalla-acciones">
          <Boton icono={Pencil} aria-label={`Editar membresía ${p.nombre}`} onClick={() => abrir(p)}>Editar</Boton>
          <label className="pantalla-boton pantalla-boton--icono plan-archivo" title="Cambiar imagen" aria-busy={imagenGuardando === p.id}>
            <ImagePlus size={18} aria-hidden="true" />
            <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" aria-label={`Cambiar imagen de ${p.nombre}`} disabled={imagenGuardando !== null}
              onChange={(evento) => { cambiarImagen(p.id, evento.target.files?.[0]); evento.target.value = ''; }} />
          </label>
          <Boton icono={Trash2} className="pantalla-boton--icono" title="Eliminar" aria-label={`Eliminar membresía ${p.nombre}`} onClick={() => { setMensaje(null); setPorEliminar(p); }} />
        </div>
      ),
    },
  ];

  return (
    <Pantalla>
      <Encabezado titulo="Planes" detalle="Lo que vendes en recepción y lo que cada plan abre en la app.">
        {(carga.estado !== 'listo' || planes.length > 0) && <Boton principal icono={Plus} disabled={carga.estado !== 'listo'} onClick={() => abrir(FORMULARIO_INICIAL)}>Nuevo plan</Boton>}
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}
      <Lista
        carga={carga}
        nombre="planes"
        etiqueta="Planes de membresía"
        columnas={columnas}
        filas={planes}
        total={planes.length}
        vacio={{
          icono: CreditCard,
          titulo: 'Aún no hay planes',
          detalle: 'Crea el primero para poder cobrar membresías en recepción.',
          accion: <Boton principal icono={Plus} onClick={() => abrir(FORMULARIO_INICIAL)}>Crear el primer plan</Boton>,
        }}
      />
      {porEliminar && (
        <DialogoConfirmar
          titulo="¿Eliminar el plan?"
          mensaje={`«${porEliminar.nombre}» dejará de ofrecerse. Si tiene pagos o socios, no se puede eliminar.`}
          textoConfirmar="Eliminar"
          onConfirmar={async () => {
            try {
              await membresiasApi.eliminarTipo(porEliminar.id);
            } catch (error) {
              throw new Error(error?.sinRespuesta ? error.message : 'No se pudo eliminar. Puede tener pagos o socios asociados.', { cause: error });
            }
            setMensaje({ tipo: 'exito', texto: `Plan «${porEliminar.nombre}» eliminado.` });
            setPorEliminar(null);
            await carga.recargar();
          }}
          onCancelar={() => setPorEliminar(null)}
        />
      )}
    </Pantalla>
  );
};

const FormularioPlan = ({ plan, moneda, onVolver, onGuardado }) => {
  const [datos, setDatos] = useState(() => ({
    nombre: plan.nombre,
    precio: String(plan.precio),
    duracionDias: String(plan.duracionDias),
    beneficios: plan.beneficios || '',
    incluyeComidas: Boolean(plan.incluyeComidas),
    incluyeFotoFisico: Boolean(plan.incluyeFotoFisico),
  }));
  const [intento, setIntento] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const errores = intento ? revisar(datos) : {};
  const cambiar = (campo, valor) => { setDatos((actual) => ({ ...actual, [campo]: valor })); setError(''); };
  const campo = (nombre) => ({ value: datos[nombre], error: errores[nombre], onChange: (evento) => cambiar(nombre, evento.target.value) });

  const enviar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setIntento(true);
    if (Object.keys(revisar(datos)).length) {
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setGuardando(true);
    setError('');
    const envio = { ...datos, nombre: datos.nombre.trim(), precio: Number(precioDe(datos.precio)), duracionDias: Number(datos.duracionDias), beneficios: datos.beneficios.trim() };
    try {
      if (plan.id) await membresiasApi.actualizarTipo(plan.id, envio);
      else await membresiasApi.crearTipo(envio);
      await onGuardado(envio.nombre);
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar el plan.');
      setGuardando(false);
    }
  };

  return (
    <Formulario
      titulo={plan.id ? `Editar «${plan.nombre}»` : 'Nuevo plan'}
      volver="Volver a planes"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          {error && <Aviso tipo="error">{error}</Aviso>}
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Guardando…' : plan.id ? 'Guardar cambios' : 'Guardar plan'}</Boton>
        </>
      )}
    >
      <Seccion titulo="El plan">
        <Campo ancho etiqueta="Nombre" maxLength={50} placeholder="Ej. Mensual" {...campo('nombre')} />
        <Campo etiqueta={`Precio (${moneda})`} inputMode="decimal" placeholder="Ej. 30.50" {...campo('precio')} />
        <Campo etiqueta="Duración en días" type="number" min="1" step="1" inputMode="numeric" {...campo('duracionDias')} />
        <Campo ancho opcional etiqueta="Beneficios" como="textarea" rows={3} maxLength={2000} placeholder={'Acceso a todas las áreas\nEvaluación mensual'} ayuda="Uno por línea. El socio los ve en la app." {...campo('beneficios')} />
      </Seccion>
      <Seccion titulo="Qué abre en la app" detalle="Lo que no marques le sale con candado al socio de este plan.">
        <div className="es-ancho">
          {FUNCIONES.map(({ campo: clave, icono: Icono, nombre, detalle }) => (
            <label key={clave} className="pantalla-casilla">
              <input type="checkbox" checked={datos[clave]} onChange={(evento) => cambiar(clave, evento.target.checked)} />
              <Icono size={20} className="plan-funcion" aria-hidden="true" />
              <span>{nombre}<small>{detalle}</small></span>
            </label>
          ))}
          {plan.id && <p className="pantalla-ayuda">El cambio vale desde ya para quienes tienen este plan.</p>}
        </div>
      </Seccion>
    </Formulario>
  );
};

export default Membresias;
