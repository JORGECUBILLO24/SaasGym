import { useCallback, useRef, useState } from 'react';
import { Camera, KeyRound, Send, Settings2, Unlock, UserPlus, Users, UserX } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import {
  Aviso, Boton, Buscar, Campo, Dialogo, Encabezado, enfocarPrimerError, Estado, Filtros, Formulario, Pantalla, Seccion,
} from '../../../components/pantalla/Pantalla';
import { Lista } from '../../../components/pantalla/Estados';
import { authStorage, personalApi, puestosApi, sucursalesApi, usuariosApi } from '../../../services/api';
import { normalizar } from '../../../utils/busquedaEjercicios';
import { crearClaveTemporal } from '../../../utils/claveTemporal';
import { prepararImagen } from '../../../utils/imagen';
import { ETIQUETAS_ROL } from '../../../utils/textos';
import { useCarga } from '../../../utils/useCarga';
import './usuarios.css';

const ROL_API_POR_UI = {
  Administrador: 'ROLE_ADMIN',
  Entrenador: 'ROLE_ENTRENADOR',
  Recepcionista: 'ROLE_RECEPCIONISTA',
};
const ROLES = Object.keys(ROL_API_POR_UI);
const AYUDA_ROL = {
  Administrador: 'Entra a todo el panel.',
  Entrenador: 'Trabaja con rutinas y socios.',
  Recepcionista: 'Registra pagos y entradas.',
};

const crearFormularioInicial = (sucursalId = '') => ({
  nombre: '', apellido: '', correo: '', telefono: '', rol: '', password: '', sucursalId, fotoUrl: '',
});

const mapearPersonalApi = (persona) => ({
  id: persona.id,
  nombre: [persona.nombres, persona.apellidos].filter(Boolean).join(' ').trim() || persona.email || 'Usuario',
  correo: persona.email || '',
  telefono: persona.telefono || '',
  rol: ETIQUETAS_ROL[persona.rol] || persona.rol || 'Sin rol',
  puestoId: persona.puestoId || '',
  puesto: persona.puesto || '',
  sucursalId: persona.sucursalId || '',
  activo: Boolean(persona.activo),
});

const revisar = (datos) => {
  const errores = {};
  if (!datos.nombre.trim()) errores.nombre = 'Escribe los nombres.';
  if (!datos.apellido.trim()) errores.apellido = 'Escribe los apellidos.';
  if (!/^\S+@\S+\.\S+$/.test(datos.correo.trim())) errores.correo = 'Escribe un correo válido.';
  if (!datos.rol) errores.rol = 'Elige un rol.';
  if (!datos.sucursalId) errores.sucursalId = 'Elige una sucursal.';
  if (datos.password.length < 8) errores.password = 'Usa al menos 8 caracteres o genera una.';
  return errores;
};

// La API lo rechaza igual: esto solo evita ofrecer un botón que no va a funcionar.
const esOtroAdministrador = (persona) => persona.rol === 'Administrador' && persona.id !== authStorage.getUser()?.id;

const Usuarios = () => {
  const [personal, setPersonal] = useState([]);
  const [sucursales, setSucursales] = useState([]);
  const [puestos, setPuestos] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [formulario, setFormulario] = useState(crearFormularioInicial);
  const [registrando, setRegistrando] = useState(false);
  const [gestionando, setGestionando] = useState(null);
  const [cambiandoClave, setCambiandoClave] = useState(null);
  const [porDesactivar, setPorDesactivar] = useState(null);
  const [consulta, setConsulta] = useState('');
  const [rol, setRol] = useState('');

  const cargarPersonal = useCallback(async () => {
    const [lista, sedes, conPuestos] = await Promise.all([
      personalApi.listar(), sucursalesApi.listar(), puestosApi.listar().catch(() => null), // sin puestos se siguen dando roles
    ]);
    setPuestos(conPuestos?.puestos || []);
    setPersonal(lista.map(mapearPersonalApi));
    setSucursales(sedes);
    setFormulario((actual) => ({ ...actual, sucursalId: actual.sucursalId || sedes[0]?.id || '' }));
  }, []);

  const carga = useCarga(cargarPersonal);

  /** Hace la acción, avisa y vuelve a leer la lista si cambió. */
  const ejecutar = async (accion, exito, fallo, recargar = false) => {
    setGestionando(null);
    setMensaje(null);
    try {
      await accion();
      setMensaje({ tipo: 'exito', texto: exito });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || fallo });
      return;
    }
    if (recargar) await carga.recargar();
  };

  const cambiarRol = (persona, nuevo) => ejecutar(
    () => personalApi.actualizarRol(persona.id, ROL_API_POR_UI[nuevo]),
    `Rol de ${persona.nombre} actualizado a ${nuevo}.`, 'No se pudo actualizar el rol.', true,
  );

  const darPuesto = (persona, puesto) => ejecutar(
    () => personalApi.asignarPuesto(persona.id, puesto.id),
    `${persona.nombre} ahora tiene el puesto ${puesto.nombre}.`, 'No se pudo dar el puesto.', true,
  );

  // HU-04 CA3: solo administración llega a esta pantalla; la API además lo exige (403).
  const cambiarSucursal = (persona, sucursalId) => {
    const destino = sucursales.find((s) => s.id === sucursalId)?.nombre || 'Sin sucursal';
    return ejecutar(
      () => personalApi.actualizarSucursal(persona.id, sucursalId || null),
      `${persona.nombre} ahora pertenece a ${destino}. Deberá iniciar sesión de nuevo.`, 'No se pudo cambiar la sucursal.', true,
    );
  };

  const desactivar = async () => {
    await personalApi.eliminar(porDesactivar.id);
    setMensaje({ tipo: 'exito', texto: `${porDesactivar.nombre} fue desactivado correctamente.` });
    await carga.recargar();
    setPorDesactivar(null);
  };

  if (registrando) {
    return (
      <RegistroPersonal
        formulario={formulario}
        onCambio={setFormulario}
        sucursales={sucursales}
        onVolver={() => setRegistrando(false)}
        onRegistrado={async () => {
          setRegistrando(false);
          const texto = `${formulario.nombre.trim()} ${formulario.apellido.trim()} ya puede iniciar sesión con ${formulario.correo.trim()}.`;
          setFormulario(crearFormularioInicial(formulario.sucursalId));
          setMensaje({ tipo: 'exito', texto });
          await carga.recargar();
        }}
      />
    );
  }

  const sinDatos = carga.estado === 'listo' && !personal.length;
  const abrirRegistro = () => { setMensaje(null); setRegistrando(true); };
  const palabras = normalizar(consulta).split(' ').filter(Boolean);
  const filtrados = personal.filter((p) => (!rol || p.rol === rol)
    && palabras.every((palabra) => normalizar(`${p.nombre} ${p.correo} ${p.telefono}`).includes(palabra)));

  const columnas = [
    { id: 'usuario', titulo: 'Usuario', principal: true, ancho: '26%', celda: (p) => <><strong>{p.nombre}</strong><small>{p.correo || p.telefono || 'Sin contacto'}</small></> },
    {
      id: 'rol',
      titulo: 'Rol o puesto',
      ancho: '22%',
      silueta: 'campo',
      celda: (p) => (
        <select
          value={p.puestoId || p.rol}
          disabled={!p.activo}
          onChange={(e) => {
            const puesto = puestos.find((x) => x.id === e.target.value);
            return puesto ? darPuesto(p, puesto) : cambiarRol(p, e.target.value);
          }}
          aria-label={`Cambiar rol de ${p.nombre}`}
        >
          {!ROLES.includes(p.rol) && <option value={p.rol}>{p.rol}</option>}
          {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
          {puestos.length > 0 && (
            <optgroup label="Puestos">
              {puestos.map((x) => <option key={x.id} value={x.id}>{x.nombre}</option>)}
            </optgroup>
          )}
          {p.puestoId && !puestos.some((x) => x.id === p.puestoId) && <option value={p.puestoId}>{p.puesto}</option>}
        </select>
      ),
    },
    {
      id: 'sucursal',
      titulo: 'Sucursal asignada',
      ancho: '22%',
      silueta: 'campo',
      celda: (p) => (
        <select value={p.sucursalId} disabled={!p.activo} onChange={(e) => cambiarSucursal(p, e.target.value)} aria-label={`Cambiar sucursal de ${p.nombre}`}>
          <option value="">Sin sucursal</option>
          {sucursales.map((s) => <option key={s.id} value={s.id}>{s.nombre}</option>)}
        </select>
      ),
    },
    { id: 'estado', titulo: 'Estado', ancho: '12%', silueta: 'etiqueta', celda: (p) => <Estado>{p.activo ? 'Activo' : 'Inactivo'}</Estado> },
    {
      id: 'acciones',
      titulo: 'Acciones',
      silueta: 'boton',
      celda: (p) => <Boton icono={Settings2} disabled={!p.activo} aria-label={`Gestionar la cuenta de ${p.nombre}`} aria-haspopup="dialog" onClick={() => setGestionando(p)}>Gestionar</Boton>,
    },
  ];

  return (
    <Pantalla>
      <Encabezado titulo="Personal" detalle="Quién trabaja en el gimnasio, qué puede hacer y en qué sucursal.">
        {!sinDatos && <Boton principal icono={UserPlus} disabled={carga.estado !== 'listo'} onClick={abrirRegistro}>Registrar personal</Boton>}
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}
      {(carga.estado === 'cargando' || personal.length > 0) && (
        <Filtros>
          <Buscar etiqueta="Buscar por nombre, correo o teléfono" valor={consulta} onCambio={setConsulta} />
          <select aria-label="Filtrar por rol" value={rol} onChange={(e) => setRol(e.target.value)}>
            <option value="">Todos los roles</option>
            {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
          </select>
        </Filtros>
      )}
      <Lista
        carga={carga}
        nombre="personal"
        etiqueta="Personal"
        columnas={columnas}
        filas={filtrados}
        total={personal.length}
        vacio={{
          icono: Users,
          titulo: 'Todavía no hay personal registrado',
          detalle: 'Aquí verás a administradores, entrenadores y recepcionistas, con su rol y su sucursal.',
          accion: <Boton principal icono={UserPlus} onClick={abrirRegistro}>Registrar a la primera persona</Boton>,
        }}
        onQuitarFiltros={() => { setConsulta(''); setRol(''); }}
      />

      {gestionando && (
        <Dialogo titulo={`Cuenta de ${gestionando.nombre}`} detalle={gestionando.correo} onCerrar={() => setGestionando(null)}>
          <div className="personal-acciones">
            <Boton icono={Send} onClick={() => ejecutar(
              () => usuariosApi.enviarEnlacePassword(gestionando.id),
              `Enlace de restablecimiento enviado a ${gestionando.correo}.`, 'No se pudo enviar el enlace de restablecimiento.',
            )}>Enviar enlace para restablecer la contraseña</Boton>
            {esOtroAdministrador(gestionando) ? (
              <p className="pantalla-ayuda">Cada administrador cambia su propia contraseña. Si la olvidó, envíale el enlace.</p>
            ) : (
              <Boton icono={KeyRound} onClick={() => { setMensaje(null); setCambiandoClave(gestionando); setGestionando(null); }}>Cambiar contraseña</Boton>
            )}
            <div>
              <Boton icono={Unlock} onClick={() => ejecutar(
                () => usuariosApi.desbloquear(gestionando.id),
                `${gestionando.nombre} ya puede volver a iniciar sesión.`, 'No se pudo desbloquear la cuenta.',
              )}>Desbloquear</Boton>
              <p className="pantalla-ayuda">Quita la espera por intentos fallidos de inicio de sesión.</p>
            </div>
            <Boton peligro icono={UserX} onClick={() => { setMensaje(null); setPorDesactivar(gestionando); setGestionando(null); }}>Desactivar</Boton>
          </div>
          <Boton onClick={() => setGestionando(null)}>Cerrar</Boton>
        </Dialogo>
      )}

      {cambiandoClave && (
        <DialogoClave
          persona={cambiandoClave}
          onCerrar={() => setCambiandoClave(null)}
          onGuardada={() => {
            setMensaje({ tipo: 'exito', texto: `Contraseña actualizada para ${cambiandoClave.nombre}.` });
            setCambiandoClave(null);
          }}
        />
      )}

      {porDesactivar && (
        <DialogoConfirmar
          titulo={`¿Desactivar a ${porDesactivar.nombre}?`}
          mensaje="Ya no podrá iniciar sesión. Su historial no se borra."
          textoConfirmar="Sí, desactivar"
          onConfirmar={desactivar}
          onCancelar={() => setPorDesactivar(null)}
        />
      )}
    </Pantalla>
  );
};

const DialogoClave = ({ persona, onCerrar, onGuardada }) => {
  const [clave, setClave] = useState('');
  const [error, setError] = useState('');
  const [guardando, setGuardando] = useState(false);

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    if (clave.length < 8) {
      setError('Usa al menos 8 caracteres.');
      return;
    }
    setGuardando(true);
    try {
      await usuariosApi.cambiarPassword(persona.id, clave);
      onGuardada();
    } catch (fallo) {
      setError(fallo.message || 'No se pudo cambiar la contraseña.');
      setGuardando(false);
    }
  };

  return (
    <Dialogo titulo="Cambiar contraseña" detalle={`${persona.nombre} · ${persona.correo}`} onCerrar={onCerrar}>
      <form noValidate onSubmit={guardar} className="grid gap-4">
        <Campo
          etiqueta="Nueva contraseña"
          autoComplete="off"
          data-foco-inicial
          value={clave}
          error={error}
          ayuda="Al menos 8 caracteres."
          onChange={(e) => { setClave(e.target.value); setError(''); }}
          accion={<button type="button" onClick={() => { setClave(crearClaveTemporal()); setError(''); }}>Generar</button>}
        />
        <div className="pantalla-dialogo-pie">
          <Boton onClick={onCerrar}>Cancelar</Boton>
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Guardando…' : 'Guardar contraseña'}</Boton>
        </div>
      </form>
    </Dialogo>
  );
};

const RegistroPersonal = ({ formulario, onCambio, sucursales, onVolver, onRegistrado }) => {
  const [intento, setIntento] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [preparandoFoto, setPreparandoFoto] = useState(false);
  const [error, setError] = useState('');
  const selectorFoto = useRef(null);
  const errores = intento ? revisar(formulario) : {};
  const campo = (name) => ({
    id: `personal-${name}`, name, value: formulario[name], error: errores[name],
    onChange: (e) => { const { value } = e.target; onCambio((actual) => ({ ...actual, [name]: value })); setError(''); },
  });

  const cambiarFoto = async (evento) => {
    const archivo = evento.target.files?.[0];
    evento.target.value = '';
    if (!archivo || preparandoFoto || guardando) return;
    setPreparandoFoto(true);
    setError('');
    try {
      const fotoUrl = await prepararImagen(archivo, { maxLado: 512, calidad: 0.8, maxBytesEntrada: 5 * 1024 * 1024 });
      onCambio((actual) => ({ ...actual, fotoUrl }));
    } catch (fallo) {
      setError(fallo.message || 'No se pudo preparar la foto.');
    } finally {
      setPreparandoFoto(false);
    }
  };

  const enviar = async (evento) => {
    evento.preventDefault();
    if (preparandoFoto || guardando) return;
    setIntento(true);
    if (Object.keys(revisar(formulario)).length) {
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setGuardando(true);
    setError('');
    try {
      await personalApi.registrar({
        nombres: formulario.nombre,
        apellidos: formulario.apellido,
        email: formulario.correo,
        telefono: formulario.telefono,
        password: formulario.password,
        rol: ROL_API_POR_UI[formulario.rol],
        especialidad: formulario.rol,
        sucursalId: formulario.sucursalId,
        fotoUrl: formulario.fotoUrl,
      });
      await onRegistrado();
    } catch (fallo) {
      setError(fallo.message || 'No se pudo registrar al personal.');
      setGuardando(false);
    }
  };

  return (
    <Formulario
      titulo="Registrar personal"
      volver="Volver a personal"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          {error && <Aviso tipo="error">{error}</Aviso>}
          <Boton type="submit" principal disabled={guardando || preparandoFoto}>{guardando ? 'Registrando…' : 'Registrar'}</Boton>
        </>
      )}
    >
      <Seccion titulo="Datos personales">
        <Campo etiqueta="Nombres del empleado" autoComplete="off" {...campo('nombre')} />
        <Campo etiqueta="Apellidos" autoComplete="off" {...campo('apellido')} />
        <Campo etiqueta="Teléfono" opcional type="tel" autoComplete="off" {...campo('telefono')} />
        <div className="es-ancho personal-foto">
          {formulario.fotoUrl ? <img src={formulario.fotoUrl} alt="Foto elegida" /> : <span aria-hidden="true"><Camera size={26} /></span>}
          <input ref={selectorFoto} type="file" accept="image/png,image/jpeg,image/webp,image/gif" className="sr-only" tabIndex={-1} aria-label="Seleccionar foto del personal" onChange={cambiarFoto} />
          <Boton disabled={guardando || preparandoFoto} onClick={() => selectorFoto.current?.click()}
            aria-label={formulario.fotoUrl ? 'Cambiar foto del personal' : 'Subir foto del personal'}>
            {preparandoFoto ? 'Preparando…' : formulario.fotoUrl ? 'Cambiar foto' : 'Subir foto'}
          </Boton>
        </div>
      </Seccion>
      <Seccion titulo="Trabajo" detalle="El rol decide a qué partes del sistema entra.">
        <Campo etiqueta="Rol en el sistema" como="select" ayuda={AYUDA_ROL[formulario.rol]} {...campo('rol')}>
          <option value="" disabled>Selecciona un rol</option>
          {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
        </Campo>
        <Campo etiqueta="Sucursal asignada" como="select" {...campo('sucursalId')}>
          <option value="">Selecciona una sucursal</option>
          {sucursales.map((s) => <option key={s.id} value={s.id}>{s.nombre}</option>)}
        </Campo>
      </Seccion>
      <Seccion titulo="Acceso" detalle="Con estos datos inicia sesión.">
        <Campo etiqueta="Correo electrónico (usuario)" type="email" autoComplete="off" {...campo('correo')} />
        <Campo etiqueta="Contraseña de acceso" autoComplete="off" {...campo('password')}
          accion={<button type="button" onClick={() => onCambio((actual) => ({ ...actual, password: crearClaveTemporal() }))}>Generar</button>} />
      </Seccion>
    </Formulario>
  );
};

export default Usuarios;
