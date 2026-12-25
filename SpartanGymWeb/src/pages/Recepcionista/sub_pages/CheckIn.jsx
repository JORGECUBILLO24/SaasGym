import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import QRCode from 'qrcode';
import {
  AlertCircle,
  Camera,
  CheckCircle2,
  Clock,
  Loader2,
  MonitorPlay,
  QrCode,
  RefreshCw,
  RotateCcw,
  TriangleAlert,
  XCircle,
} from 'lucide-react';
import Avatar from '../../../components/Avatar';
import { filtrarSocios } from '../../../components/BuscadorSocio';
import { Aviso, Boton, Buscar, Encabezado, Pantalla, Tabla } from '../../../components/pantalla/Pantalla';
import { asistenciasApi, operacionApi, sociosApi, urlArchivoApi } from '../../../services/api';
import { abrirPantallaAsistencia, SEGUNDOS_RESULTADO } from '../../PantallaAsistencia/canalAsistencia';
import { claseEstado, plural, textoVisible } from '../../../utils/textos';
import { usePublicadorAsistencia } from '../../PantallaAsistencia/usePublicadorAsistencia';
import './checkin.css';

const MAXIMO_RESULTADOS = 6;

const normalizarTexto = (valor) =>
  String(valor || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .trim()
    .toLowerCase();

const extraerMensajeError = (error, respaldo) => {
  const mensaje = error?.message || '';

  try {
    const cuerpo = JSON.parse(mensaje);
    return cuerpo.message || cuerpo.error || respaldo;
  } catch {
    return mensaje || respaldo;
  }
};

const formatearFecha = (valor) => (valor ? new Date(valor).toLocaleString('es-NI') : 'N/A');

const CheckIn = () => {
  const [socios, setSocios] = useState([]);
  const [socioValidado, setSocioValidado] = useState(null);
  const [errorManual, setErrorManual] = useState('');
  const [errorQr, setErrorQr] = useState('');
  const [mensajeQr, setMensajeQr] = useState('');
  const [consulta, setConsulta] = useState('');
  const [sociosListos, setSociosListos] = useState(false);
  const resultadoRef = useRef(null);
  const [historialAccesos, setHistorialAccesos] = useState([]);
  const [validando, setValidando] = useState(false);
  const [cargandoQr, setCargandoQr] = useState(false);
  const [estadoQr, setEstadoQr] = useState('cargando');
  const [qrSesion, setQrSesion] = useState(null);
  const [qrImagen, setQrImagen] = useState('');
  const [ahora, setAhora] = useState(() => Date.now());
  // Último acceso que ve el socio en la pantalla de la entrada (se borra a los pocos segundos).
  const [accesoPantalla, setAccesoPantalla] = useState(null);

  const anunciarAcceso = useCallback((datos) => {
    setAccesoPantalla({ ...datos, pulso: Date.now() });
  }, []);

  const cargarDatos = useCallback(async () => {
    try {
      const sociosData = await sociosApi.listar();
      setSocios(sociosData);
      setSociosListos(true);
    } catch (e) {
      console.error("Error loading socios:", e);
      throw e;
    }
    
    try {
      const asistenciasData = await operacionApi.asistenciasRecientes();
      setHistorialAccesos(asistenciasData);
    } catch (e) {
      console.error("Error loading recent assistances:", e);
    }
  }, []);

  const registrarSocioValidado = useCallback((respuesta, origenAcceso) => {
    const socioApi = socios.find((socio) => (socio.usuarioId || socio.id) === respuesta.socioId);
    const nombreCompleto = respuesta.socio || `${socioApi?.nombres || ''} ${socioApi?.apellidos || ''}`.trim();

    setSocioValidado({
      ...socioApi,
      id: respuesta.socioId,
      nombres: socioApi?.nombres || nombreCompleto,
      apellidos: socioApi?.apellidos || '',
      nombreCompleto,
      tipoMembresia: respuesta.tipoMembresia || respuesta.membresia || socioApi?.tipoMembresia,
      fechaVencimiento: respuesta.fechaVencimiento || socioApi?.fechaVencimiento,
      estadoAcceso: respuesta.estadoAcceso || socioApi?.estadoAcceso,
      estadoAccesoValidado: respuesta.estado || 'Permitido',
      origenAcceso,
      fechaHoraValidacion: respuesta.fechaHora,
      mensajeValidacion: respuesta.mensaje || 'Asistencia validada.',
      reingreso: Boolean(respuesta.reingreso),
      fotoUrl: respuesta.fotoUrl || socioApi?.fotoUrl || '',
    });
    anunciarAcceso({
      nombre: nombreCompleto,
      foto: urlArchivoApi(respuesta.fotoUrl || socioApi?.fotoUrl) || '',
      permitido: normalizarTexto(respuesta.estado || 'Permitido') === 'permitido',
    });
  }, [anunciarAcceso, socios]);

  const generarSesionQr = useCallback(async () => {
    setCargandoQr(true);
    setEstadoQr('cargando');
    setErrorQr('');
    setMensajeQr('');
    setQrSesion(null);
    setQrImagen('');

    try {
      const respuesta = await asistenciasApi.qrValidacion();
      const token = String(respuesta?.token || '').trim();

      if (!token) {
        throw new Error('La API no devolvió un token QR válido.');
      }

      const imagen = await QRCode.toDataURL(token, {
        width: 640,
        margin: 4,
        errorCorrectionLevel: 'M',
        color: {
          dark: '#000000',
          light: '#ffffff',
        },
      });

      // La API envía la hora sin zona; el vencimiento se calcula con el reloj local y el TTL.
      const ttl = Number(respuesta?.ttlSegundos);
      setQrSesion({
        ...respuesta,
        ttlSegundos: Number.isFinite(ttl) && ttl > 0 ? ttl : 0,
        expiraMs: Number.isFinite(ttl) && ttl > 0 ? Date.now() + ttl * 1000 : 0,
      });
      setQrImagen(imagen);
      setEstadoQr('pendiente');
      setMensajeQr('QR listo. Pide al socio escanearlo desde su app móvil.');
    } catch (error) {
      setEstadoQr('error');
      setErrorQr(extraerMensajeError(error, 'No se pudo generar el QR de validación.'));
    } finally {
      setCargandoQr(false);
      setAhora(Date.now());
    }
  }, []);

  const consultarEstadoQr = useCallback(async () => {
    if (!qrSesion?.token || estadoQr !== 'pendiente' || cargandoQr) return;

    try {
      const respuesta = await asistenciasApi.estadoQrValidacionPorToken(qrSesion.token);
      const estado = normalizarTexto(respuesta?.estado);

      if (respuesta?.id || estado === 'permitido') {
        registrarSocioValidado(respuesta, 'QR móvil');
        setEstadoQr('validado');
        setMensajeQr(respuesta.mensaje || 'Asistencia validada.');
        setErrorQr('');
        await cargarDatos();
        return;
      }

      if (estado === 'expirado') {
        setEstadoQr('expirado');
        setMensajeQr(respuesta?.mensaje || 'QR expirado. Genera uno nuevo.');
      }
    } catch (error) {
      setErrorQr(extraerMensajeError(error, 'No se pudo consultar el estado del QR.'));
    }
  }, [cargandoQr, cargarDatos, estadoQr, qrSesion, registrarSocioValidado]);

  useEffect(() => {
    Promise.resolve()
      .then(cargarDatos)
      .catch((error) => {
        const mensaje = error?.message || '';
        if (mensaje.includes('403') || mensaje.includes('401')) {
          setErrorManual('Sesión expirada. Cierra sesión e inicia nuevamente.');
        } else {
          setErrorManual('No se pudieron cargar socios o asistencias desde la API. Verifica que el servidor este activo.');
        }
      });
  }, [cargarDatos]);

  useEffect(() => {
    Promise.resolve().then(generarSesionQr);
  }, [generarSesionQr]);

  useEffect(() => {
    const intervalo = window.setInterval(() => setAhora(Date.now()), 1000);
    return () => window.clearInterval(intervalo);
  }, []);

  useEffect(() => {
    if (!qrSesion?.token || estadoQr !== 'pendiente') return undefined;

    Promise.resolve().then(consultarEstadoQr);
    const intervalo = window.setInterval(consultarEstadoQr, 2500);
    return () => window.clearInterval(intervalo);
  }, [consultarEstadoQr, estadoQr, qrSesion?.token]);

  const expiraMs = qrSesion?.expiraMs ?? 0;
  const segundosRestantes = expiraMs ? Math.max(0, Math.ceil((expiraMs - ahora) / 1000)) : 0;

  useEffect(() => {
    if (estadoQr === 'pendiente' && expiraMs && segundosRestantes <= 0) {
      Promise.resolve().then(() => {
        setEstadoQr('expirado');
        setMensajeQr('QR expirado. Genera uno nuevo.');
      });
    }
  }, [estadoQr, expiraMs, segundosRestantes]);

  // La entrada nunca se queda sin código: el QR se renueva solo al vencer, tras un error y
  // después de mostrar la bienvenida.
  useEffect(() => {
    const espera = { expirado: 1500, error: 10_000, validado: SEGUNDOS_RESULTADO * 1000 }[estadoQr];
    if (!espera || cargandoQr) return undefined;
    const t = window.setTimeout(generarSesionQr, espera);
    return () => window.clearTimeout(t);
  }, [cargandoQr, estadoQr, generarSesionQr]);

  useEffect(() => {
    if (!accesoPantalla) return undefined;
    const t = window.setTimeout(() => setAccesoPantalla(null), SEGUNDOS_RESULTADO * 1000);
    return () => window.clearTimeout(t);
  }, [accesoPantalla]);

  const estadoPantalla = useMemo(() => ({
    estadoQr,
    qrImagen,
    expiraMs: qrSesion?.expiraMs ?? 0,
    ttlSegundos: qrSesion?.ttlSegundos ?? 0,
    acceso: accesoPantalla,
  }), [accesoPantalla, estadoQr, qrImagen, qrSesion?.expiraMs, qrSesion?.ttlSegundos]);
  const pantallaConectada = usePublicadorAsistencia(estadoPantalla);

  const registrarAcceso = async (socio, origen) => {
    if (validando) return;

    setValidando(true);
    setErrorManual('');

    try {
      const respuesta = await asistenciasApi.checkIn(socio.usuarioId || socio.id);
      // La API decide el acceso (cuenta activa, sin suspensión y membresía vigente); la entrada
      // queda registrada igual, pero aquí se muestra lo que la API dijo, no un "Permitido" fijo.
      setSocioValidado({
        ...socio,
        nombreCompleto: `${socio.nombres} ${socio.apellidos}`,
        estadoAccesoValidado: respuesta?.estado || 'Permitido',
        origenAcceso: origen,
        fechaHoraValidacion: respuesta?.fechaHora || new Date().toISOString(),
        mensajeValidacion: respuesta?.mensaje || 'Asistencia validada.',
        reingreso: Boolean(respuesta?.reingreso),
      });
      anunciarAcceso({
        nombre: `${socio.nombres} ${socio.apellidos}`.trim(),
        foto: urlArchivoApi(socio.fotoUrl) || '',
        permitido: normalizarTexto(respuesta?.estado || 'Permitido') === 'permitido',
      });
      // Si ya se está escribiendo el nombre de la próxima persona, no se borra.
      setConsulta((actual) => (actual === consulta ? '' : actual));
      // La entrada ya quedó: si la lista no se actualiza, no puede parecer que falló o se repetiría.
      await cargarDatos().catch(() => {});
    } catch (error) {
      setSocioValidado({
        ...socio,
        nombreCompleto: `${socio.nombres} ${socio.apellidos}`,
        estadoAccesoValidado: 'Denegado',
        origenAcceso: origen,
        mensajeValidacion: extraerMensajeError(error, 'Acceso denegado por la API.'),
        sinRegistrar: true,
      });
      anunciarAcceso({
        nombre: `${socio.nombres} ${socio.apellidos}`.trim(),
        foto: urlArchivoApi(socio.fotoUrl) || '',
        permitido: false,
      });
    } finally {
      setValidando(false);
    }
  };

  const registrarManual = async (socio) => {
    await registrarAcceso(socio, 'Manual');
    // En celular el resultado queda arriba del buscador: se trae a la vista.
    resultadoRef.current?.scrollIntoView?.({ block: 'nearest' });
    // El botón que se tocó ya no está; con Enter, el foco sigue en el buscador para la próxima persona.
    if (!document.activeElement?.matches('input')) resultadoRef.current?.focus({ preventScroll: true });
  };

  const reiniciarValidacion = () => {
    setSocioValidado(null);
    setErrorManual('');
    setErrorQr('');
    setMensajeQr('');
    setConsulta('');
    generarSesionQr();
  };

  return (
    <Pantalla>
      <Encabezado titulo="Validación de acceso">
        <div className="pantalla-acciones checkin-acciones">
          {(socioValidado || errorManual || errorQr || mensajeQr) && (
            <Boton icono={RotateCcw} onClick={reiniciarValidacion}>Limpiar</Boton>
          )}
          <Boton icono={MonitorPlay} onClick={abrirPantallaAsistencia} title="Abre la pantalla para la entrada; arrástrala al monitor que ven los socios">
            Pantalla de asistencia
            {pantallaConectada && <span className="checkin-conectada">Conectada</span>}
          </Boton>
        </div>
      </Encabezado>

      <div className="checkin">
        <div ref={resultadoRef} tabIndex={-1} className="checkin-resultado">
          <ResultadoEntrada socio={socioValidado} />
        </div>

        <section className="pantalla-panel checkin-qr" aria-labelledby="checkin-qr">
          <h3 id="checkin-qr">QR para validar desde móvil</h3>
          <p className="pantalla-nota">Muestra este código en recepción. El socio lo escanea en su app y confirma su asistencia.</p>

          <div className="checkin-qr-marco">
            {cargandoQr && (
              <div className="checkin-qr-velo">
                <Loader2 size={40} className="animate-spin" aria-hidden="true" />
                Generando QR
              </div>
            )}
            {qrImagen
              ? <img src={qrImagen} alt="QR de validación web" />
              : <QrCode size={86} strokeWidth={1.2} className="checkin-qr-hueco" aria-hidden="true" />}
          </div>

          <div className="checkin-qr-datos">
            <EstadoQr estadoQr={estadoQr} segundosRestantes={segundosRestantes} />
            <p className="checkin-expira"><span>Expira</span> {expiraMs ? formatearFecha(expiraMs) : 'N/A'}</p>
            <Boton icono={RefreshCw} onClick={generarSesionQr} disabled={cargandoQr}>
              {cargandoQr ? 'Generando...' : 'Generar nuevo QR'}
            </Boton>
          </div>
          {mensajeQr && <p className="pantalla-nota">{mensajeQr}</p>}
          {errorQr && <Aviso tipo="error">{errorQr}</Aviso>}
        </section>

        <BusquedaManual
          socios={socios}
          listos={sociosListos}
          error={errorManual}
          consulta={consulta}
          onConsulta={(valor) => { setConsulta(valor); setErrorManual(''); }}
          validando={validando}
          onRegistrar={registrarManual}
        />
      </div>

      <section className="pantalla-panel" aria-labelledby="checkin-historial">
        <h3 id="checkin-historial" className="checkin-historial-titulo">Historial reciente</h3>
        {historialAccesos.length === 0
          ? <p className="pantalla-vacio">No hay asistencias recientes.</p>
          : <Tabla etiqueta="Historial reciente" columnas={COLUMNAS_HISTORIAL} filas={historialAccesos} />}
      </section>
    </Pantalla>
  );
};

const COLUMNAS_HISTORIAL = [
  { id: 'socio', titulo: 'Socio', principal: true, ancho: '45%', celda: (acceso) => <strong>{acceso.socio}</strong> },
  { id: 'hora', titulo: 'Hora', celda: (acceso) => formatearFecha(acceso.fechaHora) },
  {
    id: 'estado',
    titulo: 'Estado',
    celda: (acceso) => (
      <span className={`pantalla-estado ${claseEstado(acceso.estado || 'Permitido')}`}>{textoVisible(acceso.estado) || 'Permitido'}</span>
    ),
  },
];

// Título, color e icono de cada respuesta de la API. El motivo es el mensaje que ella manda.
const RESULTADOS = {
  permitido: { titulo: 'Puede entrar', clase: 'ok', icono: CheckCircle2 },
  'sin membresia': { titulo: 'Sin membresía activa', clase: 'aviso', icono: TriangleAlert },
  suspendido: { titulo: 'Acceso suspendido', clase: 'no', icono: XCircle },
};
const DENEGADO = { titulo: 'Acceso denegado', clase: 'no', icono: XCircle };
const SIN_REGISTRAR = { titulo: 'No se registró la entrada', clase: 'no', icono: XCircle };

/** Lo que recepción tiene que leer de lejos: si entra o no, quién es y por qué. */
const ResultadoEntrada = ({ socio }) => {
  const resultado = socio && (socio.sinRegistrar ? SIN_REGISTRAR : RESULTADOS[normalizarTexto(socio.estadoAccesoValidado)] || DENEGADO);
  const Icono = resultado?.icono;
  const nombre = socio && (socio.nombreCompleto || `${socio.nombres} ${socio.apellidos}`.trim());
  const foto = socio && urlArchivoApi(socio.fotoUrl);

  return (
    <section className="pantalla-panel checkin-ficha" aria-label="Información del socio">
      <div role="status" className={`checkin-veredicto ${resultado ? `checkin-veredicto--${resultado.clase}` : ''}`}>
        {resultado ? (
          <>
            <Icono className="checkin-veredicto-icono" strokeWidth={2.4} aria-hidden="true" />
            <div>
              <p className="checkin-veredicto-titulo">{socio.reingreso && resultado.clase === 'ok' ? 'Puede volver a entrar' : resultado.titulo}</p>
              <p className="checkin-veredicto-motivo">
                {socio.mensajeValidacion || (resultado.clase === 'ok' ? 'Asistencia validada con éxito.' : 'Acceso denegado por la API.')}
              </p>
            </div>
          </>
        ) : (
          <>
            <QrCode size={32} aria-hidden="true" />
            <p>Esperando validación móvil o manual...</p>
          </>
        )}
      </div>

      {socio && (
        <div className="checkin-socio">
          <div className="checkin-foto">
            {foto
              ? <img src={foto} alt={`Foto de ${nombre || 'el socio'}`} />
              : <Camera size={36} aria-hidden="true" />}
          </div>
          <div className="checkin-socio-nombre">
            <h3>{nombre}</h3>
            <p className="pantalla-nota">{socio.email || 'Sin correo registrado'}</p>
          </div>
          <dl>
            <div><dt>Plan actual</dt><dd>{textoVisible(socio.tipoMembresia) || 'Sin membresía'}</dd></div>
            <div><dt>Vencimiento de membresía</dt><dd>{socio.fechaVencimiento || 'N/A'}</dd></div>
            <div><dt>Hora de entrada</dt><dd>{formatearFecha(socio.fechaHoraValidacion)}</dd></div>
          </dl>
        </div>
      )}
    </section>
  );
};

/** Se escribe parte del nombre y se toca a la persona: la entrada queda registrada en un paso. */
const BusquedaManual = ({ socios, listos, error, consulta, onConsulta, validando, onRegistrar }) => {
  const encontrados = useMemo(() => filtrarSocios(socios, consulta), [socios, consulta]);
  const visibles = encontrados.slice(0, MAXIMO_RESULTADOS);
  const buscando = Boolean(consulta.trim());

  const enviar = (evento) => {
    evento.preventDefault();
    // Enter solo registra si no hay duda de quién es.
    if (encontrados.length === 1) onRegistrar(encontrados[0]);
  };

  return (
    <form onSubmit={enviar} className="pantalla-panel checkin-busqueda" aria-labelledby="checkin-manual">
      <h3 id="checkin-manual">Validación manual</h3>
      <Buscar etiqueta="Buscar socio por nombre" valor={consulta} onCambio={onConsulta} />
      {error && <Aviso tipo="error">{error}</Aviso>}
      <p role="status" className="pantalla-nota">
        {!buscando ? 'Escribe el nombre o el apellido, sin importar las tildes.'
          : !listos ? 'Cargando socios…'
            : !encontrados.length ? 'No encontramos un socio con esos datos.'
              : encontrados.length > MAXIMO_RESULTADOS ? `Mostrando ${MAXIMO_RESULTADOS} de ${encontrados.length}. Escribe más para afinar.`
                : encontrados.length === 1 ? '1 socio. Pulsa Enter para registrar su entrada.' : plural(encontrados.length, 'socio', 'socios')}
      </p>
      {visibles.length > 0 && (
        <ul className="checkin-encontrados">
          {visibles.map((socio) => {
            const nombre = `${socio.nombres || ''} ${socio.apellidos || ''}`.trim();
            return (
              <li key={socio.usuarioId || socio.id}>
                <span aria-hidden="true"><Avatar fotoUrl={urlArchivoApi(socio.fotoUrl)} nombre={nombre} respaldo="SO" tamano={40} /></span>
                <span className="checkin-encontrado">
                  <strong>{nombre}</strong>
                  <small>{[textoVisible(socio.tipoMembresia) || 'Sin membresía', socio.email].filter(Boolean).join(' · ')}</small>
                </span>
                <Boton principal disabled={validando} aria-label={`Registrar entrada de ${nombre}`} onClick={() => onRegistrar(socio)}>Registrar entrada</Boton>
              </li>
            );
          })}
        </ul>
      )}
    </form>
  );
};

const EstadoQr = ({ estadoQr, segundosRestantes }) => {
  const textos = {
    cargando: 'Generando QR',
    pendiente: `Esperando app móvil (${segundosRestantes}s)`,
    validado: 'Asistencia validada',
    expirado: 'QR expirado',
    error: 'Error de QR',
  };
  const Icono = { validado: CheckCircle2, error: AlertCircle }[estadoQr] || Clock;

  return (
    <p className={`checkin-estado-qr checkin-estado-qr--${estadoQr}`}>
      <Icono size={18} aria-hidden="true" />
      {textos[estadoQr] || textos.pendiente}
    </p>
  );
};

export default CheckIn;
