import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi, authStorage, sucursalesApi } from '../services/api';
import VerificarCorreo from '../components/VerificarCorreo';
import { Building2, Mail, Phone, User } from 'lucide-react';
import { AvisoError, AvisoServidor, BotonAcceso, CampoClave, CampoTexto, MarcoAcceso } from '../components/acceso/Acceso';
import { errorDeClave, errorDeCorreo } from '../utils/claves';
import { ESPERA_MAXIMA_MS, INTERVALO_REINTENTO_MS, esErrorDeArranque, useDespertarApi } from '../utils/despertarApi';
import { FOTOS } from '../utils/fotosGimnasio';
import { useMarcaAcceso } from '../utils/marcaAcceso';

/** Las sucursales donde se puede registrar alguien. Si el servidor está arrancando, sigue intentando. */
const useSucursales = (slug) => {
  const [resultado, setResultado] = useState({ slug: '', estado: 'cargando', lista: [] });
  const [intento, setIntento] = useState(0);

  useEffect(() => {
    if (!slug) return undefined;
    let vigente = true;
    let espera;
    const limite = Date.now() + ESPERA_MAXIMA_MS;
    const pedir = async () => {
      try {
        const lista = await sucursalesApi.listarDisponibles(slug);
        if (vigente) setResultado({ slug, estado: 'lista', lista: Array.isArray(lista) ? lista : [] });
      } catch (error) {
        if (!vigente) return;
        const arrancando = esErrorDeArranque(error) && Date.now() < limite;
        const estado = { 403: 'no-disponible', 404: 'no-existe' }[error?.status] || (arrancando ? 'activando' : 'error');
        setResultado({ slug, estado, lista: [], detalle: error?.message });
        if (arrancando) espera = window.setTimeout(pedir, INTERVALO_REINTENTO_MS);
      }
    };
    void pedir();
    return () => {
      vigente = false;
      window.clearTimeout(espera);
    };
  }, [slug, intento]);

  const actual = resultado.slug === slug ? resultado : { estado: 'cargando', lista: [] };
  return { ...actual, reintentar: () => { setResultado({ slug: '', estado: 'cargando', lista: [] }); setIntento(intento + 1); } };
};

const errorDeTelefono = (telefono) => (
  !telefono.trim() || (/^[0-9+()\- ]{7,20}$/.test(telefono.trim()) && telefono.replace(/\D/g, '').length >= 7)
    ? ''
    : 'Revisa el teléfono: necesita al menos 7 números.'
);

const REVISIONES = {
  datos: ({ nombres, apellidos, telefono }) => ({
    nombres: nombres.trim() ? '' : 'Escribe tus nombres.',
    apellidos: apellidos.trim() ? '' : 'Escribe tus apellidos.',
    telefono: errorDeTelefono(telefono),
  }),
  sucursal: ({ sucursalId }) => ({ sucursalId: sucursalId ? '' : 'Elige la sucursal donde vas a entrenar.' }),
  cuenta: ({ email, password }) => ({ email: errorDeCorreo(email), password: errorDeClave(password) }),
};

/** La API explica qué dato rechazó: el mensaje va junto a ese campo, aunque esté en un paso anterior. */
const campoDelError = (mensaje) => {
  if (/correo electrónico válido/i.test(mensaje)) return ['cuenta', 'email'];
  if (/^(la|esa) contraseña/i.test(mensaje)) return ['cuenta', 'password'];
  if (/teléfono/i.test(mensaje)) return ['datos', 'telefono'];
  if (/sucursal/i.test(mensaje)) return ['sucursal', 'sucursalId'];
  return [];
};

const TITULOS = { gimnasio: '¿En qué gimnasio?', datos: 'Crea tu cuenta', sucursal: 'Elige tu sucursal', cuenta: 'Tu correo y contraseña' };

/** El nombre de cada paso en la barra de avance. */
const NOMBRES_PASO = { datos: 'Tus datos', sucursal: 'Sucursal', cuenta: 'Tu cuenta' };

const FOTO_PASO = { gimnasio: FOTOS.dominadas, datos: FOTOS.mancuernas, sucursal: FOTOS.salon, cuenta: FOTOS.piso, codigo: FOTOS.manos, activada: FOTOS.sentadilla };

const Avance = ({ pasos, numero }) => (
  <div className="acceso-avance">
    <p>Paso {numero + 1} de {pasos.length}</p>
    <ol>
      {pasos.map((paso, indice) => (
        <li key={paso} data-listo={indice <= numero} aria-current={indice === numero ? 'step' : undefined}>{NOMBRES_PASO[paso]}</li>
      ))}
    </ol>
  </div>
);

const Registro = () => {
  const navigate = useNavigate();
  const [parametros] = useSearchParams();
  const { activando, reintentar: despertar } = useDespertarApi();

  // El enlace de un gimnasio (/registro?gimnasio=…) dice dónde se crea la cuenta; si no, el que ya
  // recuerda este navegador; y si no hay ninguno, se pregunta.
  const [slugDelEnlace] = useState(() => (parametros.get('gimnasio') || '').trim().toLowerCase());
  const [slug, setSlug] = useState(() => slugDelEnlace || authStorage.getGymSlugConocido());
  const [codigo, setCodigo] = useState(slug);
  const marca = useMarcaAcceso(slug);
  const sucursales = useSucursales(slug);

  const [paso, setPaso] = useState(slug ? 'datos' : 'gimnasio');
  const [datos, setDatos] = useState({ nombres: '', apellidos: '', email: '', telefono: '', password: '', sucursalId: '' });
  const [errores, setErrores] = useState({});
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);

  // Con una sola sucursal no hay nada que elegir: el paso no aparece.
  const pasos = sucursales.lista.length > 1 ? ['datos', 'sucursal', 'cuenta'] : ['datos', 'cuenta'];
  const pasoVisible = sucursales.estado === 'no-existe' && paso !== 'gimnasio' ? 'gimnasio' : paso;
  const sucursalId = datos.sucursalId || (sucursales.lista.length === 1 ? sucursales.lista[0].id : '');
  const numero = pasos.indexOf(pasoVisible);
  const consulta = slug && sucursales.estado !== 'no-existe' ? `?gimnasio=${encodeURIComponent(slug)}` : '';
  const servidorArrancando = activando || sucursales.estado === 'activando';

  const campo = (nombre) => ({
    id: `registro-${nombre}`,
    name: nombre,
    value: datos[nombre],
    error: errores[nombre],
    onChange: (valor) => {
      setDatos((previos) => ({ ...previos, [nombre]: valor }));
      setErrores((previos) => ({ ...previos, [nombre]: '' }));
      setError('');
    },
  });

  const enfocar = (nombre) => window.setTimeout(() => document.getElementById(`registro-${nombre}`)?.focus());

  const ir = (nuevo) => {
    setPaso(nuevo);
    setErrores({});
    setError('');
  };

  const registrar = async () => {
    setEnviando(true);
    try {
      authStorage.setGymSlug(slug);
      const respuesta = await authApi.registerSocio({ ...datos, sucursalId });
      authStorage.clear();
      if (respuesta?.verificacionPendiente) {
        ir('codigo');
        return;
      }
      navigate(`/login${consulta}`);
    } catch (err) {
      if (esErrorDeArranque(err)) {
        despertar();
        setError('El servidor no respondió y no pudimos confirmar tu registro. Espera un momento y vuelve a intentarlo.');
        return;
      }
      const [pasoMalo, campoMalo] = campoDelError(err.message || '');
      if (campoMalo && (pasoMalo === 'cuenta' || pasos.includes(pasoMalo))) {
        setPaso(pasoMalo);
        setErrores({ [campoMalo]: err.message });
        enfocar(campoMalo);
      } else {
        setError(err.message || 'No se pudo completar el registro.');
      }
    } finally {
      setEnviando(false);
    }
  };

  const continuar = (evento) => {
    evento.preventDefault();
    setError('');

    if (pasoVisible === 'gimnasio') {
      const nuevo = codigo.trim().toLowerCase();
      if (!nuevo) {
        setErrores({ gimnasio: 'Escribe el código de tu gimnasio.' });
        enfocar('gimnasio');
        return;
      }
      if (nuevo === slug) sucursales.reintentar();
      setSlug(nuevo);
      ir('datos');
      return;
    }

    const nuevos = REVISIONES[pasoVisible]({ ...datos, sucursalId });
    setErrores(nuevos);
    const malo = Object.keys(nuevos).find((nombre) => nuevos[nombre]);
    if (malo) {
      enfocar(malo);
      return;
    }
    if (pasoVisible === 'cuenta') void registrar();
    else ir(pasos[numero + 1]);
  };

  // El panel web es para el personal: la persona socia usa la app. Tras confirmar el correo se
  // cierra la sesión que abrió la API y se le indica que ya puede entrar.
  const cuentaVerificada = async () => {
    try {
      await authApi.logout();
    } catch {
      // Sin conexión la cookie vence sola; la cuenta ya quedó activa.
    }
    authStorage.clear();
    ir('activada');
  };

  const comun = {
    marca,
    paso: pasoVisible,
    foto: FOTO_PASO[pasoVisible],
    volver: slugDelEnlace ? `/g/${encodeURIComponent(slugDelEnlace)}` : '/',
    frase: 'Regístrate antes de llegar',
    apoyo: 'Crea tu cuenta aquí y activa tu plan en recepción.',
  };

  if (pasoVisible === 'codigo') {
    return (
      <MarcoAcceso {...comun} titulo="Confirma tu correo">
        <VerificarCorreo email={datos.email.trim()} gimnasioSlug={slug} onVerificado={cuentaVerificada} onCancelar={() => ir('cuenta')} />
      </MarcoAcceso>
    );
  }

  if (pasoVisible === 'activada') {
    return (
      <MarcoAcceso {...comun} titulo="Tu cuenta está lista">
        <p role="status" className="acceso-descripcion">
          Confirmamos tu correo. Entra a la app de {marca.nombre} con tu correo y tu contraseña, y activa tu plan en recepción.
        </p>
      </MarcoAcceso>
    );
  }

  const esUltimo = pasoVisible === 'cuenta';
  // Sin sucursales no se puede terminar: se avisa desde el primer paso, no al final.
  const sinSucursales = sucursales.estado === 'lista' && sucursales.lista.length === 0;
  const listo = sucursales.estado === 'lista' && !sinSucursales && !activando;

  return (
    <MarcoAcceso
      {...comun}
      titulo={TITULOS[pasoVisible]}
      descripcion={pasoVisible === 'datos' ? `Para entrenar en ${marca.esProducto ? slug : marca.nombre}.` : undefined}
    >
      <form onSubmit={continuar} noValidate aria-busy={enviando}>
        {numero >= 0 && <Avance pasos={pasos} numero={numero} />}

        {pasoVisible === 'gimnasio' && (
          <CampoTexto
            id="registro-gimnasio"
            etiqueta="Código del gimnasio"
            icono={Building2}
            autoComplete="organization"
            autoCapitalize="none"
            spellCheck={false}
            value={codigo}
            onChange={(valor) => { setCodigo(valor); setErrores({}); }}
            required
            error={errores.gimnasio || (sucursales.estado === 'no-existe' && codigo.trim().toLowerCase() === slug ? 'No encontramos un gimnasio con ese código.' : '')}
            ayuda="Es el nombre corto de tu gimnasio, con guiones en vez de espacios. Pídelo en recepción."
          />
        )}

        {pasoVisible === 'datos' && (
          <>
            <CampoTexto {...campo('nombres')} etiqueta="Nombres" icono={User} autoComplete="given-name" maxLength={100} required />
            <CampoTexto {...campo('apellidos')} etiqueta="Apellidos" icono={User} autoComplete="family-name" maxLength={100} required />
            <CampoTexto {...campo('telefono')} etiqueta="Teléfono" icono={Phone} opcional type="tel" autoComplete="tel" />
          </>
        )}

        {pasoVisible === 'sucursal' && (
          <fieldset className="acceso-opciones" aria-describedby={errores.sucursalId ? 'registro-sucursalId-error' : undefined}>
            <legend className="sr-only">Sucursal</legend>
            {sucursales.lista.map((sucursal, indice) => (
              <label key={sucursal.id}>
                <input
                  id={indice === 0 ? 'registro-sucursalId' : undefined}
                  type="radio"
                  name="sucursalId"
                  value={sucursal.id}
                  checked={String(datos.sucursalId) === String(sucursal.id)}
                  onChange={() => campo('sucursalId').onChange(sucursal.id)}
                />
                {sucursal.nombre}
              </label>
            ))}
            {errores.sucursalId && <p id="registro-sucursalId-error" className="acceso-campo-error">{errores.sucursalId}</p>}
          </fieldset>
        )}

        {esUltimo && (
          <>
            <CampoTexto {...campo('email')} etiqueta="Correo electrónico" icono={Mail} type="email" autoComplete="email" required />
            <CampoClave {...campo('password')} etiqueta="Contraseña" conRequisitos required />
          </>
        )}

        {servidorArrancando && pasoVisible !== 'gimnasio' && <AvisoServidor />}
        {error && <AvisoError>{error}</AvisoError>}
        {sinSucursales && pasoVisible !== 'gimnasio' && (
          <AvisoError>Este gimnasio todavía no recibe registros por la web. Pide tu cuenta en recepción.</AvisoError>
        )}
        {/* Un gimnasio suspendido: la API explica el motivo y reintentar no cambiaría nada. */}
        {sucursales.estado === 'no-disponible' && pasoVisible !== 'gimnasio' && <AvisoError>{sucursales.detalle}</AvisoError>}
        {sucursales.estado === 'error' && pasoVisible !== 'gimnasio' && (
          <AvisoError>
            <p>No pudimos cargar las sucursales.</p>
            <button type="button" className="acceso-enlace" onClick={sucursales.reintentar}>Reintentar</button>
          </AvisoError>
        )}

        <div className={numero > 0 ? 'acceso-acciones' : undefined}>
          {numero > 0 && <button type="button" className="acceso-enlace" onClick={() => ir(pasos[numero - 1])}>Atrás</button>}
          <BotonAcceso ocupado={enviando} disabled={pasoVisible !== 'gimnasio' && !listo}>
            {enviando ? 'Creando tu cuenta…' : esUltimo ? 'Crear mi cuenta' : 'Continuar'}
          </BotonAcceso>
        </div>
      </form>

      <p className="acceso-pie">
        ¿Ya tienes cuenta? Entra desde la app. Si trabajas en el gimnasio, <Link className="acceso-enlace" to={`/login${consulta}`}>inicia sesión aquí</Link>
      </p>
    </MarcoAcceso>
  );
};

export default Registro;
