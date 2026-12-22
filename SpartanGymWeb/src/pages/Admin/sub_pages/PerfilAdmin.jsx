import { useEffect, useId, useRef, useState } from 'react';
import { AlertCircle, Building2, CheckCircle2, KeyRound, Mail, Phone, RefreshCw, Save, ShieldCheck, User } from 'lucide-react';
import { guardarCuentaActual, leerCuentaActual } from '../../../utils/cuentaActual';
import { prepararImagen } from '../../../utils/imagen';
import { ETIQUETAS_ROL } from '../../../utils/textos';
import Avatar from '../../../components/Avatar';
import { authApi, authStorage, cerrarSesionServidor, operacionApi, personalApi, sucursalesApi } from '../../../services/api';
import { useSucursalGlobal } from '../../../context/SucursalContext';

// Datos personales que versiones anteriores dejaban en el navegador. Ya nadie los lee.
const CLAVES_ANTIGUAS = ['saasGym.adminProfile', 'saasgym_personal'];

const CONTRASENAS_VACIAS = { actual: '', nueva: '', repetida: '' };

const leerPerfilApi = (datos) => ({
  nombres: datos.nombres || '',
  apellidos: datos.apellidos || '',
  correo: datos.email || '',
  telefono: datos.telefono || '',
});

const mismoCorreo = (uno, otro) => uno.trim().toLowerCase() === otro.trim().toLowerCase();

const PerfilAdmin = () => {
  // Lo último que confirmó la API; null mientras no haya respondido.
  const [perfil, setPerfil] = useState(null);
  const [rol, setRol] = useState('');
  const [errorCarga, setErrorCarga] = useState(false);
  const [intento, setIntento] = useState(0);
  const [fotoUrl, setFotoUrl] = useState(() => leerCuentaActual().fotoUrl || '');
  const [errorFoto, setErrorFoto] = useState('');
  const [subiendoFoto, setSubiendoFoto] = useState(false);
  const fotoTocadaLocalmente = useRef(false);

  useEffect(() => {
    CLAVES_ANTIGUAS.forEach((clave) => window.localStorage.removeItem(clave));
  }, []);

  useEffect(() => {
    let vigente = true;
    operacionApi.perfil()
      .then((datos) => {
        if (!vigente) return;
        setPerfil(leerPerfilApi(datos));
        setRol(ETIQUETAS_ROL[datos.rol] || datos.rol || '');
        if (fotoTocadaLocalmente.current) return;
        const remota = datos.fotoUrl || '';
        setFotoUrl(remota);
        const cuenta = leerCuentaActual();
        if ((cuenta.fotoUrl || '') !== remota) {
          guardarCuentaActual({ ...cuenta, fotoUrl: remota });
        }
      })
      .catch(() => { if (vigente) setErrorCarga(true); });
    return () => { vigente = false; };
  }, [intento]);

  const reintentar = () => {
    setErrorCarga(false);
    setIntento((actual) => actual + 1);
  };

  const guardarFoto = async (preparar, respaldoError) => {
    if (subiendoFoto) return;
    setErrorFoto('');
    setSubiendoFoto(true);
    fotoTocadaLocalmente.current = true;
    try {
      const nueva = await preparar();
      await operacionApi.actualizarFoto(nueva);
      setFotoUrl(nueva);
      guardarCuentaActual({ ...leerCuentaActual(), fotoUrl: nueva });
    } catch (error) {
      setErrorFoto(error.message || respaldoError);
    } finally {
      setSubiendoFoto(false);
    }
  };

  const cambiarFoto = (evento) => {
    const archivo = evento.target.files?.[0];
    evento.target.value = '';
    if (!archivo) return;
    guardarFoto(
      () => prepararImagen(archivo, { maxLado: 512, calidad: 0.8, maxBytesEntrada: 5 * 1024 * 1024 }),
      'No se pudo actualizar la foto.',
    );
  };

  if (!perfil) {
    return (
      <div className="tarjeta-perfil rounded-2xl border border-white/10 bg-[#090909] p-6 text-white">
        {errorCarga ? (
          <div role="alert" className="flex flex-col items-start gap-4 sm:flex-row sm:items-center sm:justify-between">
            <p className="flex items-center gap-2 text-sm font-bold text-(--sp-rojo)">
              <AlertCircle size={18} className="shrink-0" />
              No se pudieron cargar tus datos. Revisa la conexión y vuelve a intentarlo.
            </p>
            <button
              type="button"
              onClick={reintentar}
              className="inline-flex items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-bold text-white transition-colors hover:bg-white/10"
            >
              <RefreshCw size={16} /> Reintentar
            </button>
          </div>
        ) : (
          <p role="status" className="text-sm font-medium text-gray-400">Cargando tus datos…</p>
        )}
      </div>
    );
  }

  const nombre = [perfil.nombres, perfil.apellidos].filter(Boolean).join(' ');

  return (
    <div className="mx-auto flex w-full max-w-5xl flex-col gap-6 pb-10 text-white">
      <section
        aria-label="Foto y rol"
        className="tarjeta-perfil grid grid-cols-[auto_minmax(0,1fr)] items-center gap-x-5 gap-y-4 rounded-2xl border border-white/10 bg-[#090909] p-5 sm:grid-cols-[auto_minmax(0,1fr)_auto] sm:p-6"
      >
        <Avatar fotoUrl={fotoUrl} nombre={nombre} email={perfil.correo} tamano={76} respaldo="AD" />
        <div className="min-w-0">
          <h2 className="break-words text-xl font-black text-white">{nombre || perfil.correo}</h2>
          <p className="mt-1 flex items-center gap-1.5 text-sm font-medium text-gray-400">
            <ShieldCheck size={16} className="shrink-0 text-red-500" aria-hidden="true" />
            <span className="sr-only">Rol: </span>
            <span>{rol}</span>
          </p>
        </div>
        <div className="col-span-2 flex flex-wrap items-center gap-2 sm:col-span-1">
          <label className={`rounded-lg border border-white/10 bg-white/5 px-3 py-2 text-sm font-bold text-gray-200 transition-colors focus-within:ring-2 focus-within:ring-red-500 hover:bg-white/10 ${
            subiendoFoto ? 'pointer-events-none cursor-wait opacity-50' : 'cursor-pointer'
          }`}>
            {subiendoFoto ? 'Guardando...' : 'Cambiar foto'}
            <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" disabled={subiendoFoto} onChange={cambiarFoto} />
          </label>
          {fotoUrl && (
            <button
              type="button"
              onClick={() => guardarFoto(async () => '', 'No se pudo quitar la foto.')}
              disabled={subiendoFoto}
              className="rounded-lg border border-white/10 bg-white/5 px-3 py-2 text-sm font-bold text-gray-300 transition-colors hover:text-white disabled:cursor-wait disabled:opacity-50"
            >
              Quitar foto
            </button>
          )}
        </div>
        {errorFoto && <p role="alert" className="col-span-full text-sm text-(--sp-rojo)">{errorFoto}</p>}
      </section>

      <FormularioDatos perfil={perfil} onGuardado={setPerfil} />
      <FormularioContrasena />
      <SucursalMostrada />
    </div>
  );
};

const FormularioDatos = ({ perfil, onGuardado }) => {
  const [datos, setDatos] = useState(perfil);
  // Aparte de los datos a propósito: la contraseña no se guarda en ningún lado.
  const [passwordActual, setPasswordActual] = useState('');
  const [guardando, setGuardando] = useState(false);
  const [guardado, setGuardado] = useState(false);
  const [error, setError] = useState('');
  // El correo es el usuario de inicio de sesión: cambiarlo exige la contraseña actual.
  const cambiaCorreo = !mismoCorreo(datos.correo, perfil.correo);

  const cambiar = (evento) => {
    setDatos({ ...datos, [evento.target.name]: evento.target.value });
    setGuardado(false);
  };

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setGuardando(true);
    setGuardado(false);
    setError('');

    const enviado = {
      nombres: datos.nombres.trim(),
      apellidos: datos.apellidos.trim(),
      email: datos.correo.trim(),
      telefono: datos.telefono.trim(),
    };

    try {
      const respuesta = await personalApi.actualizarPerfil({
        ...enviado,
        passwordActual: cambiaCorreo ? passwordActual : undefined,
      });

      // El token está emitido para el correo anterior: tras cambiarlo hay que volver a entrar.
      if (cambiaCorreo) {
        await cerrarSesionServidor();
        authStorage.clear();
        window.location.assign('/login');
        return;
      }

      // Se muestra lo que quedó guardado, no lo que se escribió.
      const confirmado = leerPerfilApi({ ...enviado, ...respuesta });
      guardarCuentaActual({
        ...leerCuentaActual(),
        username: confirmado.correo,
        email: confirmado.correo,
        name: [confirmado.nombres, confirmado.apellidos].filter(Boolean).join(' '),
      });
      setDatos(confirmado);
      onGuardado(confirmado);
      setGuardado(true);
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudieron guardar los datos.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <Tarjeta titulo="Datos personales" onSubmit={guardar}>
      <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
        <Campo icono={User} etiqueta="Nombres" name="nombres" autoComplete="given-name" required value={datos.nombres} onChange={cambiar} />
        {/* La API ignora un apellido vacío: si ya hay uno, se puede corregir pero no borrar. */}
        <Campo icono={User} etiqueta="Apellidos" name="apellidos" autoComplete="family-name" required={Boolean(perfil.apellidos)} value={datos.apellidos} onChange={cambiar} />
        <Campo icono={Mail} etiqueta="Correo" name="correo" type="email" autoComplete="email" required value={datos.correo} onChange={cambiar} />
        <Campo icono={Phone} etiqueta="Teléfono" name="telefono" type="tel" autoComplete="tel" value={datos.telefono} onChange={cambiar} />
        {cambiaCorreo && (
          <Campo
            icono={KeyRound}
            etiqueta="Contraseña actual (para cambiar el correo)"
            type="password"
            autoComplete="current-password"
            required
            value={passwordActual}
            onChange={(evento) => setPasswordActual(evento.target.value)}
            ayuda="Al guardar tendrás que iniciar sesión con el correo nuevo."
          />
        )}
      </div>
      <PieFormulario error={error} exito={guardado ? 'Guardado' : ''}>
        <button type="submit" disabled={guardando} className={BOTON_PRINCIPAL}>
          <Save size={17} /> {guardando ? 'Guardando...' : 'Guardar datos'}
        </button>
      </PieFormulario>
    </Tarjeta>
  );
};

const FormularioContrasena = () => {
  const [claves, setClaves] = useState(CONTRASENAS_VACIAS);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const [exito, setExito] = useState('');
  const [noCoincide, setNoCoincide] = useState(false);

  const cambiar = (evento) => {
    setClaves({ ...claves, [evento.target.name]: evento.target.value });
    setExito('');
    setNoCoincide(false);
  };

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setError('');
    setExito('');
    if (claves.nueva !== claves.repetida) {
      setError('Las contraseñas nuevas no coinciden.');
      setNoCoincide(true);
      return;
    }

    setGuardando(true);
    try {
      // La API cierra las sesiones abiertas y devuelve una nueva para este navegador.
      authStorage.setSession(await authApi.cambiarPassword({ passwordActual: claves.actual, passwordNueva: claves.nueva }));
      setClaves(CONTRASENAS_VACIAS);
      setExito('Contraseña cambiada');
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo cambiar la contraseña.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <Tarjeta titulo="Cambiar contraseña" detalle="Al cambiarla se cierra tu sesión en los demás dispositivos." onSubmit={guardar}>
      <div className="grid grid-cols-1 gap-5 sm:grid-cols-3">
        <Campo icono={KeyRound} etiqueta="Contraseña actual" name="actual" type="password" autoComplete="current-password" required value={claves.actual} onChange={cambiar} />
        <Campo icono={KeyRound} etiqueta="Nueva contraseña" name="nueva" type="password" autoComplete="new-password" minLength={8} required value={claves.nueva} onChange={cambiar} ayuda="Mínimo 8 caracteres." />
        <Campo icono={KeyRound} etiqueta="Repite la nueva contraseña" name="repetida" type="password" autoComplete="new-password" minLength={8} required value={claves.repetida} onChange={cambiar} aria-invalid={noCoincide} />
      </div>
      <PieFormulario error={error} exito={exito}>
        <button type="submit" disabled={guardando} className={BOTON_PRINCIPAL}>
          <KeyRound size={17} /> {guardando ? 'Guardando...' : 'Cambiar contraseña'}
        </button>
      </PieFormulario>
    </Tarjeta>
  );
};

/** El único lugar del panel donde se elige la sucursal que filtra el inicio y los reportes. */
const SucursalMostrada = () => {
  const { sucursalActivaId, setSucursalActivaId } = useSucursalGlobal();
  const [sucursales, setSucursales] = useState(null);
  const [error, setError] = useState(false);
  const id = useId();

  useEffect(() => {
    let vigente = true;
    sucursalesApi.listar()
      .then((lista) => { if (vigente) setSucursales(lista); })
      .catch(() => { if (vigente) setError(true); });
    return () => { vigente = false; };
  }, []);

  const fueraDeLaLista = sucursalActivaId && !sucursales?.some((sucursal) => sucursal.id === sucursalActivaId);

  return (
    <section className="tarjeta-perfil rounded-2xl border border-white/10 bg-[#090909] p-5 sm:p-6">
      <label htmlFor={id} className="flex items-center gap-2 text-lg font-black text-white">
        <Building2 size={18} className="shrink-0 text-red-500" aria-hidden="true" />
        Sucursal que se muestra
      </label>
      <p id={`${id}-detalle`} className="mt-1 text-sm text-gray-400">
        Filtra los reportes y, en el inicio, las cifras de socios, ingresos y pendientes. Solo cambia lo que ves en este navegador.
      </p>
      <select
        id={id}
        aria-describedby={`${id}-detalle`}
        value={sucursalActivaId}
        onChange={(evento) => setSucursalActivaId(evento.target.value)}
        className="campo-sistema select-legible mt-4 w-full rounded-xl border border-white/10 bg-[#111] px-4 py-3 text-white outline-none transition-colors focus:border-red-600 sm:max-w-sm"
      >
        <option value="">Todas las sucursales</option>
        {fueraDeLaLista && (
          <option value={sucursalActivaId}>
            {sucursales ? 'La sucursal elegida ya no está en la lista' : 'La sucursal elegida antes'}
          </option>
        )}
        {sucursales?.map((sucursal) => <option key={sucursal.id} value={sucursal.id}>{sucursal.nombre}</option>)}
      </select>
      {error && <p role="alert" className="mt-3 text-sm text-(--sp-rojo)">No se pudieron cargar las sucursales.</p>}
    </section>
  );
};

const BOTON_PRINCIPAL = 'inline-flex w-full items-center justify-center gap-2 rounded-xl bg-red-600 px-6 py-3 text-sm font-black text-white transition-colors hover:bg-red-700 disabled:cursor-wait disabled:opacity-60 sm:w-auto';

const Tarjeta = ({ titulo, detalle, onSubmit, children }) => {
  const id = useId();
  return (
    <form
      onSubmit={onSubmit}
      aria-labelledby={id}
      className="tarjeta-perfil rounded-2xl border border-white/10 bg-[#090909] p-5 sm:p-6"
    >
      <h2 id={id} className="text-lg font-black text-white">{titulo}</h2>
      {detalle && <p className="mt-1 text-sm text-gray-400">{detalle}</p>}
      <div className="mt-5">{children}</div>
    </form>
  );
};

const Campo = ({ icono: Icono, etiqueta, ayuda, ...campo }) => {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="mb-2 block text-sm font-bold text-gray-300">{etiqueta}</label>
      <span className="relative block">
        <Icono className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" size={16} aria-hidden="true" />
        <input
          id={id}
          aria-describedby={ayuda ? `${id}-ayuda` : undefined}
          className="campo-sistema w-full rounded-xl border border-white/10 bg-[#111] py-3 pl-10 pr-4 text-white outline-none transition-colors focus:border-red-600"
          {...campo}
        />
      </span>
      {ayuda && <p id={`${id}-ayuda`} className="mt-2 text-xs text-gray-400">{ayuda}</p>}
    </div>
  );
};

const PieFormulario = ({ error, exito, children }) => (
  <div className="mt-6 flex flex-col gap-3 border-t border-white/5 pt-5 sm:flex-row sm:items-center sm:justify-end">
    {error && (
      <p role="alert" className="flex items-center gap-2 text-sm font-bold text-(--sp-rojo) sm:mr-auto">
        <AlertCircle size={16} className="shrink-0" /> {error}
      </p>
    )}
    {exito && (
      <p role="status" className="flex items-center gap-2 text-sm font-bold text-(--sp-verde) sm:mr-auto">
        <CheckCircle2 size={16} className="shrink-0" /> {exito}
      </p>
    )}
    {children}
  </div>
);

export default PerfilAdmin;
