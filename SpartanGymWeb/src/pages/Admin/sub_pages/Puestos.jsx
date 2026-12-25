import { useCallback, useState } from 'react';
import { BadgeCheck, Pencil, Plus, Trash2 } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import { Lista } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Campo, Encabezado, enfocarPrimerError, Formulario, Pantalla, Seccion } from '../../../components/pantalla/Pantalla';
import { puestosApi } from '../../../services/api';
import { ETIQUETAS_ROL, plural } from '../../../utils/textos';
import { useALaVista } from '../../../utils/useALaVista';
import { useCarga } from '../../../utils/useCarga';

const NUEVO = { nombre: '', rol: 'ROLE_RECEPCIONISTA', permisos: [] };

/** Permisos a medida: cada puesto parte de un rol y dice qué de ese rol puede hacer. */
const Puestos = () => {
  const [puestos, setPuestos] = useState([]);
  const [permisos, setPermisos] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [editando, setEditando] = useState(null);
  const [porQuitar, setPorQuitar] = useState(null);
  const refAviso = useALaVista(mensaje);

  const cargar = useCallback(async () => {
    const datos = await puestosApi.listar();
    setPuestos(datos.puestos);
    setPermisos(datos.permisos);
  }, []);
  const carga = useCarga(cargar);
  const nombreDe = (id) => permisos.find((permiso) => permiso.id === id)?.nombre || id;

  if (editando) {
    return (
      <EditarPuesto
        puesto={editando}
        permisos={permisos}
        onVolver={() => setEditando(null)}
        onGuardado={async (nombre) => {
          setEditando(null);
          setMensaje({ tipo: 'exito', texto: `Puesto «${nombre}» guardado.` });
          await carga.recargar();
        }}
      />
    );
  }

  const crear = () => { setMensaje(null); setEditando(NUEVO); };
  return (
    <Pantalla>
      <Encabezado titulo="Puestos" detalle="Lo que cada quien puede hacer dentro de su rol. Quien no tiene puesto puede todo lo de su rol.">
        {puestos.length > 0 && <Boton principal icono={Plus} onClick={crear}>Crear puesto</Boton>}
      </Encabezado>
      {mensaje && <div ref={refAviso} className="scroll-mt-20"><Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso></div>}
      <Lista
        carga={carga}
        nombre="puestos"
        etiqueta="Puestos"
        columnas={[
          { id: 'nombre', titulo: 'Puesto', principal: true, ancho: '20%', celda: (p) => <><strong>{p.nombre}</strong><small>{ETIQUETAS_ROL[p.rol]}</small></> },
          { id: 'puede', titulo: 'Puede', ancho: '45%', celda: (p) => (p.permisos.length ? p.permisos.map(nombreDe).join('. ') : 'Solo consultar') },
          { id: 'personas', titulo: 'Lo tienen', celda: (p) => plural(p.personas, 'persona', 'personas') },
          {
            id: 'acciones',
            titulo: 'Acciones',
            silueta: 'boton',
            celda: (p) => (
              <span className="flex flex-wrap gap-2">
                <Boton icono={Pencil} aria-label={`Cambiar el puesto ${p.nombre}`} onClick={() => { setMensaje(null); setEditando(p); }}>Cambiar</Boton>
                <Boton icono={Trash2} aria-label={`Quitar el puesto ${p.nombre}`} onClick={() => { setMensaje(null); setPorQuitar(p); }}>Quitar</Boton>
              </span>
            ),
          },
        ]}
        filas={puestos}
        total={puestos.length}
        vacio={{
          icono: BadgeCheck,
          titulo: 'Todavía no hay puestos',
          detalle: 'Por ejemplo, una cajera que cobra pero no cambia precios. Después se le asigna a cada quien en Personal.',
          accion: <Boton principal icono={Plus} onClick={crear}>Crear el primer puesto</Boton>,
        }}
      />
      {porQuitar && (
        <DialogoConfirmar
          titulo={`¿Quitar el puesto ${porQuitar.nombre}?`}
          mensaje="Solo se puede quitar si nadie lo tiene."
          textoConfirmar="Sí, quitar"
          onConfirmar={async () => {
            await puestosApi.quitar(porQuitar.id);
            setMensaje({ tipo: 'exito', texto: `Puesto «${porQuitar.nombre}» quitado.` });
            setPorQuitar(null);
            await carga.recargar();
          }}
          onCancelar={() => setPorQuitar(null)}
        />
      )}
    </Pantalla>
  );
};

const EditarPuesto = ({ puesto, permisos, onVolver, onGuardado }) => {
  const [datos, setDatos] = useState({ nombre: puesto.nombre, rol: puesto.rol, permisos: puesto.permisos });
  const [error, setError] = useState('');
  const [errorNombre, setErrorNombre] = useState('');
  const [guardando, setGuardando] = useState(false);
  const posibles = permisos.filter((permiso) => permiso.roles.includes(datos.rol));

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    if (datos.nombre.trim().length < 2) {
      setErrorNombre('Escribe el nombre del puesto.');
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setGuardando(true);
    setError('');
    const pedido = { nombre: datos.nombre.trim(), rol: datos.rol, permisos: datos.permisos.filter((id) => posibles.some((p) => p.id === id)) };
    try {
      await (puesto.id ? puestosApi.cambiar(puesto.id, pedido) : puestosApi.crear(pedido));
      await onGuardado(pedido.nombre);
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar el puesto.');
      setGuardando(false);
    }
  };

  const marcar = (id) => setDatos((actual) => ({
    ...actual, permisos: actual.permisos.includes(id) ? actual.permisos.filter((otro) => otro !== id) : [...actual.permisos, id],
  }));

  return (
    <Formulario
      titulo={puesto.id ? `Cambiar el puesto ${puesto.nombre}` : 'Crear puesto'}
      detalle={puesto.personas ? `Vale al momento para ${plural(puesto.personas, 'la persona que lo tiene', 'personas que lo tienen')}.` : undefined}
      volver="Volver a puestos"
      onVolver={onVolver}
      onSubmit={guardar}
      pie={(
        <>
          {error && <Aviso tipo="error">{error}</Aviso>}
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Guardando…' : 'Guardar puesto'}</Boton>
        </>
      )}
    >
      <Seccion titulo="El puesto" detalle="El rol decide a qué panel entra.">
        <Campo etiqueta="Nombre" maxLength={60} autoComplete="off" value={datos.nombre} error={errorNombre}
          onChange={(e) => { setDatos({ ...datos, nombre: e.target.value }); setErrorNombre(''); }} />
        <Campo etiqueta="Rol" como="select" value={datos.rol} disabled={Boolean(puesto.id)}
          ayuda={puesto.id ? 'El rol no se cambia: crea otro puesto.' : undefined}
          onChange={(e) => setDatos({ ...datos, rol: e.target.value })}>
          {['ROLE_ADMIN', 'ROLE_RECEPCIONISTA', 'ROLE_ENTRENADOR'].map((rol) => <option key={rol} value={rol}>{ETIQUETAS_ROL[rol]}</option>)}
        </Campo>
      </Seccion>
      <Seccion titulo="Qué puede hacer" detalle="Lo que no marques lo rechaza el sistema, aunque llegue con un enlace guardado.">
        <fieldset className="es-ancho grid gap-x-6 sm:grid-cols-2">
          <legend className="sr-only">Permisos</legend>
          {posibles.map((permiso) => (
            <label key={permiso.id} className="pantalla-casilla">
              <input type="checkbox" checked={datos.permisos.includes(permiso.id)} onChange={() => marcar(permiso.id)} />
              <span>{permiso.nombre}</span>
            </label>
          ))}
        </fieldset>
        {datos.rol === 'ROLE_ADMIN' && (
          <p className="es-ancho pantalla-nota">Personal, puestos, claves de conexión y datos de facturación quedan solo para administradores sin puesto.</p>
        )}
      </Seccion>
    </Formulario>
  );
};

export default Puestos;
