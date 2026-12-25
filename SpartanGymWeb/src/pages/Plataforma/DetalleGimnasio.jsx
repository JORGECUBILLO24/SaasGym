import { useCallback, useEffect, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { ExternalLink } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { formatearMoneda } from '../../utils/configuracionApp';
import { fechaCorta, fechaDia, fechaYHora, haceCuanto } from '../../utils/fechaLocal';
import { estadoGimnasio, etiquetaSuscripcion } from '../../utils/suscripcion';
import UsoPlan from '../../components/UsoPlan';
import { MODULOS, nombreModulo } from '../../utils/modulosPlan';
import Dialogo from './Dialogo';
import Estado from './Estado';
import LineaVigencia from './LineaVigencia';
import RestaurarAcceso from './RestaurarAcceso';
import SociosPorMes from './SociosPorMes';
import Volver from './Volver';
import { CambiarPlan } from './FormulariosPlan';
import { AnularPago, CambiarPrecio, CambiarVigencia, DarDias, RegistrarPago } from './FormulariosSuscripcion';

const DetalleGimnasio = () => {
  const { id } = useParams();
  return <Detalle key={id} id={id} />;
};

const Detalle = ({ id }) => {
  const [gimnasio, setGimnasio] = useState(null);
  const [administradores, setAdministradores] = useState(null);
  const [error, setError] = useState('');
  const [aviso, setAviso] = useState('');
  const [abierto, setAbierto] = useState(null);

  // Un envío que falló pudo haberse guardado: no se registra otro hasta ver los datos de ahora.
  const [porComprobar, setPorComprobar] = useState(false);
  const ultima = useRef(0);
  const avisoRef = useRef(null);
  const enfocarAviso = useRef(false);

  const pedir = useCallback(() => {
    ultima.current += 1;
    const esta = ultima.current;
    const siEsLaUltima = (hacer) => (valor) => { if (esta === ultima.current) hacer(valor); };
    return plataformaApi.detalle(id).then(
      siEsLaUltima((datos) => { setGimnasio(datos); setError(''); setPorComprobar(false); }),
      siEsLaUltima((errorApi) => setError(errorApi instanceof TypeError ? 'Revisa tu conexión.' : errorApi.message || 'No se pudo cargar el gimnasio.')),
    );
  }, [id]);
  const pedirAdministradores = useCallback(
    () => plataformaApi.administradores(id).then(setAdministradores).catch(() => setAdministradores(false)), [id],
  );

  useEffect(() => {
    void pedir();
    void pedirAdministradores();
  }, [pedir, pedirAdministradores]);

  // El botón que abrió el diálogo puede ya no existir: el foco pasa a lo que se hizo.
  useEffect(() => {
    if (aviso && enfocarAviso.current) avisoRef.current?.focus();
    enfocarAviso.current = false;
  }, [aviso]);

  const reintentar = () => {
    void pedir();
    if (!administradores) void pedirAdministradores();
  };
  const cerrar = (revisar) => {
    setAbierto(null);
    if (!revisar) return;
    setPorComprobar(true);
    void pedir();
  };
  const abrir = (nombre, pago) => { setAviso(''); setAbierto({ nombre, pago }); };
  const avisar = (mensaje) => {
    setAviso(mensaje);
    void pedir();
  };
  const alTerminar = (mensaje) => {
    setAbierto(null);
    enfocarAviso.current = true;
    avisar(mensaje);
  };
  const Formulario = abierto && DIALOGOS[abierto.nombre];

  return (
    <div className="pf-pila">
      <Volver />
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">{gimnasio ? `No se pudo actualizar la página. ${error}` : error}</p>
          <button type="button" onClick={reintentar} className="pf-boton">Reintentar</button>
        </div>
      )}
      {!gimnasio && !error && <p role="status" className="pf-suave">Cargando gimnasio…</p>}
      {gimnasio && (
        <>
          <Encabezado gimnasio={gimnasio} />
          {aviso && <p ref={avisoRef} tabIndex={-1} role="status" className="pf-aviso">{aviso}</p>}
          <div className="pf-detalle">
            <div className="pf-pila">
              <Suscripcion suscripcion={gimnasio.suscripcion} abrir={abrir} porComprobar={porComprobar} />
              {gimnasio.plan && <Plan plan={gimnasio.plan} abrir={abrir} />}
              <Pagos pagos={gimnasio.pagos} onAnular={(pago) => abrir('anular', pago)} />
              <Historial eventos={gimnasio.historial} />
            </div>
            <div className="pf-pila">
              <Contacto gimnasio={gimnasio} administradores={administradores} onReintentar={pedirAdministradores} />
              <section aria-labelledby="titulo-socios" className="pf-panel pf-pila">
                <h2 id="titulo-socios" className="pf-h2">Socios nuevos por mes</h2>
                <SociosPorMes meses={gimnasio.sociosNuevosPorMes} />
              </section>
              <Moneda key={gimnasio.moneda} gimnasio={gimnasio} onHecho={avisar} />
              <Acceso gimnasio={gimnasio} abrir={abrir} puedeRestaurar={Array.isArray(administradores)} />
            </div>
          </div>
          {Formulario && <Formulario gimnasio={gimnasio} administradores={administradores || []} pago={abierto.pago} onHecho={alTerminar} onCerrar={cerrar} />}
        </>
      )}
    </div>
  );
};

const Dato = ({ nombre, children, title }) => <div title={title}><dt>{nombre}</dt><dd>{children}</dd></div>;

const Encabezado = ({ gimnasio }) => (
  <header className="pf-pila">
    <div>
      <div className="pf-titular"><h1 className="pf-h1">{gimnasio.nombre}</h1><Estado {...estadoGimnasio(gimnasio)} /></div>
      <p className="pf-suave">{gimnasio.slug}</p>
      {/* Suspendido a mano no tiene página: la dirección responde que no está disponible. */}
      {gimnasio.activo && <a href={`/g/${gimnasio.slug}`} target="_blank" rel="noreferrer" className="pf-boton mt-3"><ExternalLink size={16} aria-hidden="true" /> Ver su página</a>}
    </div>
    <dl className="pf-datos">
      <Dato nombre="Socios con acceso">{gimnasio.sociosConAccesoHoy}</Dato>
      <Dato nombre="Socios registrados">{gimnasio.sociosRegistrados}</Dato>
      <Dato nombre="Sucursales">{gimnasio.sucursales}</Dato>
      <Dato nombre="Última actividad" title={fechaYHora(gimnasio.ultimaActividad) || undefined}>{haceCuanto(gimnasio.ultimaActividad) || 'Sin actividad'}</Dato>
      <Dato nombre="Alta">{fechaCorta(gimnasio.fechaAlta) || 'Sin dato'}</Dato>
    </dl>
  </header>
);

const Suscripcion = ({ suscripcion, abrir, porComprobar }) => {
  const { precioBase, extras, total, monedaCobro, modalidad } = suscripcion;
  const sinCobro = modalidad === 'SIN_COBRO';
  const pruebaSinPrecio = modalidad === 'PRUEBA' && !(total > 0);
  return (
    <section aria-labelledby="titulo-suscripcion" className="pf-panel pf-pila">
      <div className="pf-titular"><h2 id="titulo-suscripcion" className="pf-h2">Suscripción</h2><Estado {...etiquetaSuscripcion(suscripcion)} /></div>
      {sinCobro ? <p>No se le cobra. No vence ni se suspende por falta de pago.</p> : <LineaVigencia suscripcion={suscripcion} />}
      {pruebaSinPrecio && <p>Está en prueba: todavía no paga mensualidad.</p>}
      {!pruebaSinPrecio && (!sinCobro || total > 0) && (
        <div>
          <p><span className="pf-total">{formatearMoneda(total, monedaCobro)}</span> <span className="pf-suave">al mes</span></p>
          {extras.length > 0 && (
            <ul className="pf-renglones pf-nota pf-cifra mt-2">
              <li><span>Precio base</span><span>{formatearMoneda(precioBase, monedaCobro)}</span></li>
              {extras.map(({ nombre, monto }, indice) => <li key={`${nombre}-${indice}`}><span>{nombre}</span><span>{formatearMoneda(monto, monedaCobro)}</span></li>)}
            </ul>
          )}
        </div>
      )}
      {porComprobar && <p className="pf-nota">Hay que revisar si lo último se guardó antes de registrar otro pago o dar días.</p>}
      <div className="pf-acciones">
        <button type="button" onClick={() => abrir('pago')} disabled={porComprobar} className="pf-boton pf-boton-principal">Registrar pago</button>
        {!sinCobro && <button type="button" onClick={() => abrir('dias')} disabled={porComprobar} className="pf-boton">Dar días</button>}
        <button type="button" onClick={() => abrir('precio')} className="pf-boton">Cambiar precio</button>
        <button type="button" onClick={() => abrir('vigencia')} className="pf-boton">Cambiar cobro o fecha</button>
      </div>
    </section>
  );
};

const Plan = ({ plan, abrir }) => (
  <section aria-labelledby="titulo-plan" className="pf-panel pf-pila">
    <h2 id="titulo-plan" className="pf-h2">{plan.nombre ? `Plan ${plan.nombre}` : 'Sin plan'}</h2>
    {!plan.id && <p>No tiene límites y usa todo.</p>}
    <UsoPlan plan={plan} />
    {plan.id && (
      <p>
        <span className="pf-suave">Incluye: </span>
        {plan.modulos.length === MODULOS.length ? 'todo' : plan.modulos.map(nombreModulo).join(', ') || 'solo lo básico'}.
      </p>
    )}
    <div><button type="button" onClick={() => abrir('plan')} className="pf-boton">{plan.id ? 'Cambiar plan o dar más' : 'Asignar un plan'}</button></div>
  </section>
);

const Pagos = ({ pagos, onAnular }) => (
  <section aria-labelledby="titulo-pagos" className="pf-panel pf-pila">
    <h2 id="titulo-pagos" className="pf-h2">Pagos</h2>
    {pagos.length === 0 && <p className="pf-suave">Todavía no hay pagos.</p>}
    <ul className="pf-lista">
      {pagos.map((pago) => (
        <li key={pago.id} className="pf-titular">
          <div className="min-w-0">
            <p className={`pf-cifra ${pago.anulado ? 'pf-anulado' : ''}`}>
              <strong>{formatearMoneda(pago.monto, pago.moneda)}</strong> el {fechaDia(pago.fecha)}
            </p>
            <p className="pf-nota">
              {pago.metodo}, {pago.meses} {pago.meses === 1 ? 'mes' : 'meses'}. Registrado por {pago.registradoPor}.{pago.nota && ` ${pago.nota}`}
            </p>
            {pago.anulado && <p className="pf-nota"><span className="pf-peligro">Anulado: {pago.anuladoMotivo}</span><br />{pago.anuladoPor}, {fechaYHora(pago.anuladoEn)}</p>}
          </div>
          {!pago.anulado && (
            <button type="button" onClick={() => onAnular(pago)} aria-label={`Anular el pago del ${fechaDia(pago.fecha)}`} className="pf-boton pf-boton-chico">Anular</button>
          )}
        </li>
      ))}
    </ul>
  </section>
);

const EVENTOS = {
  GIMNASIO_REGISTRADO: 'Gimnasio registrado',
  PRECIO_CAMBIADO: 'Precio cambiado',
  PLAN_CAMBIADO: 'Plan cambiado',
  VIGENCIA_CAMBIADA: 'Cobro o fecha cambiados',
  DIAS_AGREGADOS: 'Días agregados',
  PAGO_REGISTRADO: 'Pago registrado',
  PAGO_ANULADO: 'Pago anulado',
  SUSPENDIDO_MANUAL: 'Suspendido a mano',
  REACTIVADO_MANUAL: 'Reactivado a mano',
  SUSPENDIDO_POR_PAGO: 'Se suspendió por falta de pago',
  REACTIVADO_POR_PAGO: 'Se reactivó',
  ENLACE_GENERADO: 'Enlace de acceso generado',
};
const EVENTOS_VISIBLES = 10;

const Historial = ({ eventos }) => {
  const [todos, setTodos] = useState(false);
  return (
    <section aria-labelledby="titulo-historial" className="pf-panel pf-pila">
      <h2 id="titulo-historial" className="pf-h2">Historial</h2>
      {eventos.length === 0 && <p className="pf-suave">Todavía no hay cambios.</p>}
      <ol className="pf-lista">
        {(todos ? eventos : eventos.slice(0, EVENTOS_VISIBLES)).map(({ tipo, autor, fecha, detalle }, indice) => (
          <li key={`${fecha}-${tipo}-${indice}`}>
            <p><strong>{EVENTOS[tipo] || tipo}</strong>{detalle && <span className="pf-suave">. {detalle}</span>}</p>
            <p className="pf-nota">{autor || 'Automático'}, {fechaYHora(fecha)}</p>
          </li>
        ))}
      </ol>
      {!todos && eventos.length > EVENTOS_VISIBLES && (
        <div><button type="button" onClick={() => setTodos(true)} className="pf-boton pf-boton-chico">Ver los {eventos.length}</button></div>
      )}
    </section>
  );
};

const Contacto = ({ gimnasio: { correo, telefono }, administradores, onReintentar }) => (
  <section aria-labelledby="titulo-contacto" className="pf-panel pf-pila">
    <h2 id="titulo-contacto" className="pf-h2">Contacto</h2>
    <dl className="pf-pila">
      <div><dt className="pf-nota">Correo</dt><dd>{correo ? <a href={`mailto:${correo}`} className="pf-enlace">{correo}</a> : 'Sin dato'}</dd></div>
      <div><dt className="pf-nota">Teléfono</dt><dd>{telefono ? <a href={`tel:${telefono.replace(/[^\d+-]/g, '')}`} className="pf-enlace">{telefono}</a> : 'Sin dato'}</dd></div>
      <div>
        <dt className="pf-nota">Administradores</dt>
        {administradores === null && <dd className="pf-suave">Cargando…</dd>}
        {administradores === false && <dd><span className="pf-peligro">No se pudieron cargar.</span>{' '}<button type="button" onClick={onReintentar} className="pf-enlace">Reintentar</button></dd>}
        {administradores?.length === 0 && <dd>Ninguno activo</dd>}
        {administradores && administradores.map(({ id, nombre, correo: correoAdmin }) => (
          <dd key={id} className="mt-1"><strong>{nombre}</strong><span className="pf-nota block break-all">{correoAdmin}</span></dd>
        ))}
      </div>
    </dl>
  </section>
);

const Moneda = ({ gimnasio, onHecho }) => {
  const [moneda, setMoneda] = useState(gimnasio.moneda);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');

  const guardar = async (evento) => {
    evento.preventDefault();
    setGuardando(true);
    setError('');
    try {
      await plataformaApi.cambiarMoneda(gimnasio.id, moneda);
      onHecho('Moneda actualizada. Los montos guardados no se convirtieron.');
    } catch (errorApi) {
      setError(errorApi instanceof TypeError ? 'No sabemos si se guardó. Revisa tu conexión y vuelve a guardar.' : errorApi.message || 'No se pudo cambiar la moneda.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <form onSubmit={guardar} className="pf-panel pf-pila">
      <label className="pf-campo">
        <span>Moneda del gimnasio</span>
        <select value={moneda} onChange={(evento) => setMoneda(evento.target.value)} disabled={guardando} className="pf-entrada">
          <option value="NIO">Córdobas (C$)</option>
          <option value="USD">Dólares (US$)</option>
        </select>
      </label>
      <p className="pf-nota">Es con la que el gimnasio cobra a sus socios. Al cambiarla, los montos guardados no se convierten.</p>
      {error && <p role="alert" className="pf-error">{error}</p>}
      <div><button type="submit" disabled={guardando || moneda === gimnasio.moneda} className="pf-boton">{guardando ? 'Guardando…' : 'Guardar moneda'}</button></div>
    </form>
  );
};

const Acceso = ({ gimnasio, abrir, puedeRestaurar }) => (
  <section aria-labelledby="titulo-acceso" className="pf-panel pf-pila">
    <h2 id="titulo-acceso" className="pf-h2">Acceso al gimnasio</h2>
    <p className="pf-nota">Si un administrador no puede entrar, dale un enlace para elegir otra contraseña.</p>
    <div className="pf-acciones">
      <button type="button" onClick={() => abrir('acceso')} disabled={!puedeRestaurar} className="pf-boton">Restaurar acceso</button>
      {gimnasio.activo
        ? <button type="button" onClick={() => abrir('suspender')} className="pf-boton pf-boton-quitar">Suspender gimnasio</button>
        : <button type="button" onClick={() => abrir('reactivar')} className="pf-boton">Reactivar gimnasio</button>}
    </div>
  </section>
);

const Suspender = ({ gimnasio, onHecho, onCerrar }) => {
  const enviar = async () => {
    await plataformaApi.cambiarEstado(gimnasio.id, false);
    onHecho('Suspendido. Nadie puede entrar y se cerraron sus sesiones.');
  };
  return (
    <Dialogo titulo={`¿Suspender ${gimnasio.nombre}?`} textoEnviar="Sí, suspender" textoEnviando="Suspendiendo…" peligro onEnviar={enviar} onCerrar={onCerrar}>
      <p>
        Nadie de este gimnasio podrá entrar, ni en la web ni en la app: administradores, recepción, entrenadores
        y {gimnasio.sociosConAccesoHoy} {gimnasio.sociosConAccesoHoy === 1 ? 'socio' : 'socios'} con acceso, en {gimnasio.sucursales} {gimnasio.sucursales === 1 ? 'sucursal' : 'sucursales'}.
      </p>
      <p>Se cierran todas sus sesiones ahora mismo. No se borra nada, y puedes reactivarlo cuando quieras.</p>
    </Dialogo>
  );
};

const Reactivar = ({ gimnasio, onHecho, onCerrar }) => {
  const sinPagar = gimnasio.suscripcion.estado === 'SUSPENDIDO_POR_PAGO';
  const enviar = async () => {
    await plataformaApi.cambiarEstado(gimnasio.id, true);
    onHecho(sinPagar ? 'Se quitó la suspensión manual. Sigue suspendido por falta de pago.' : 'Reactivado. Sus cuentas tienen que volver a iniciar sesión.');
  };
  return (
    <Dialogo titulo={`¿Reactivar ${gimnasio.nombre}?`} textoEnviar="Sí, reactivar" textoEnviando="Reactivando…" onEnviar={enviar} onCerrar={onCerrar}>
      {sinPagar
        ? <p>Se quita la suspensión manual, pero seguirá suspendido por falta de pago hasta que registres un pago o le des días.</p>
        : <p>Todo su personal y sus socios podrán volver a entrar, iniciando sesión de nuevo.</p>}
    </Dialogo>
  );
};

const DIALOGOS = {
  pago: RegistrarPago, dias: DarDias, precio: CambiarPrecio, vigencia: CambiarVigencia, plan: CambiarPlan, anular: AnularPago,
  acceso: RestaurarAcceso, suspender: Suspender, reactivar: Reactivar,
};

export default DetalleGimnasio;
