import { useCallback, useEffect, useMemo, useState } from 'react';
import { Ban, Check, Clock, CreditCard, DollarSign, RefreshCw, Save, User } from 'lucide-react';
import { membresiasApi, operacionApi, pagosApi, sociosApi } from '../../../services/api';
import TransferenciasPendientes from '../../../components/TransferenciasPendientes';
import BuscadorSocio from '../../../components/BuscadorSocio';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import {
  FacturaMembresiaModal,
  FacturaMembresiaResumen,
  descargarFacturaMembresiaPdf,
  imprimirFacturaMembresia,
} from '../../../components/FacturaMembresia';
import { Lista } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Buscar, Campo, Encabezado, Estado, Filtros, Opciones, Pantalla } from '../../../components/pantalla/Pantalla';
import BotonFacturaFiscal from '../../../components/FacturaFiscal';
import { usePermisos } from '../../../context/ModulosContext';
import { formatearMoneda, useConfiguracionApp } from '../../../utils/configuracionApp';
import { etiquetaEstadoPago, resumirPagos } from '../../../utils/pagos';
import { useEnvios } from '../../../utils/envios';
import { useALaVista } from '../../../utils/useALaVista';
import { useCarga } from '../../../utils/useCarga';
import './pagos.css';

const pagoVacio = {
  idSocio: '',
  idTipoMembresia: '',
  metodoPago: 'Efectivo',
};

const metodosPago = ['Efectivo', 'Tarjeta', 'Transferencia'].map((valor) => ({ valor, etiqueta: valor }));

// El mayor descuento por racha que el socio ya alcanzó (la API lo aplica igual al cobrar).
export const descuentoDeRacha = (racha) => (racha?.alcanzadas ?? [])
  .filter((r) => r.tipo === 'DESCUENTO' && Number(r.porcentaje) > 0)
  .reduce((mayor, r) => (!mayor || r.porcentaje > mayor.porcentaje ? r : mayor), null);

const precioConDescuento = (precio, porcentaje) => {
  const lista = Number(precio || 0);
  return Math.round((lista - (lista * porcentaje) / 100) * 100) / 100;
};

/**
 * Renovar planes y ver los pagos de membresía. Administración la usa con buscador de socios y
 * factura (lo que antes hacía desde Finanzas).
 */
const Pagos = ({ mostrarTransferencias = true, conBuscador = false, conFactura = false, puedeAnular: conAnular = false }) => {
  const { puede, conFiscal } = usePermisos();
  const puedeAnular = conAnular && puede('ANULAR');
  const facturaFiscal = conFiscal && puede('FACTURAS');
  const [historialPagos, setHistorialPagos] = useState([]);
  const enviar = useEnvios('cobros');
  const [socios, setSocios] = useState([]);
  const [tiposMembresia, setTiposMembresia] = useState([]);
  const [datosPago, setDatosPago] = useState(pagoVacio);
  const [terminoBusqueda, setTerminoBusqueda] = useState('');
  const [guardando, setGuardando] = useState(false);
  const [mensaje, setMensaje] = useState(null);
  const refAviso = useALaVista(mensaje);
  // De quién es el descuento: al cambiar de socio, el del anterior no puede quedarse en el resumen.
  const [descuento, setDescuento] = useState(null);
  const [factura, setFactura] = useState(null);
  const [porAnular, setPorAnular] = useState(null);
  const [facturaAbierta, setFacturaAbierta] = useState(false);
  const [descargandoFactura, setDescargandoFactura] = useState(false);
  const configuracion = useConfiguracionApp();
  const formatearMonto = (valor) => formatearMoneda(valor, configuracion.currency);

  const cargarDatos = useCallback(async () => {
    const [pagos, sociosData, tipos] = await Promise.all([
      operacionApi.pagos(),
      sociosApi.listar(),
      membresiasApi.tipos(),
    ]);
    setHistorialPagos(pagos);
    setSocios(sociosData);
    setTiposMembresia(tipos);
  }, []);
  const carga = useCarga(cargarDatos);

  // Al elegir socio, recepción ve si su racha le da descuento antes de cobrar.
  useEffect(() => {
    if (!datosPago.idSocio) return undefined;
    let vigente = true;
    const { idSocio } = datosPago;
    sociosApi.ficha(idSocio)
      .then((ficha) => { if (vigente) setDescuento({ idSocio, valor: descuentoDeRacha(ficha?.racha) }); })
      .catch(() => { if (vigente) setDescuento({ idSocio, valor: null, fallo: true }); });
    return () => { vigente = false; };
  // eslint-disable-next-line react-hooks/exhaustive-deps -- solo importa el socio
  }, [datosPago.idSocio]);

  const actualizar = () => (carga.estado === 'error' ? carga.reintentar() : cargarDatos()
    .catch(() => setMensaje({ tipo: 'error', texto: 'No se pudieron actualizar los pagos.' })));

  // Al elegir socio se propone el plan que pidió, si todavía existe. Si no pidió, se conserva el ya
  // elegido, salvo que fuera la propuesta del socio anterior.
  const elegirSocio = (idSocio) => {
    const socio = socios.find((item) => String(item.id) === idSocio);
    const planSiguienteId = socio?.tipoMembresiaSiguienteId;
    const planDisponible = tiposMembresia.some((tipo) => String(tipo.id) === String(planSiguienteId));
    const anterior = socios.find((item) => String(item.id) === datosPago.idSocio);
    const eraPropuesta = anterior?.tipoMembresiaSiguienteId != null
      && String(anterior.tipoMembresiaSiguienteId) === datosPago.idTipoMembresia;
    const planPropio = eraPropuesta ? '' : datosPago.idTipoMembresia;
    setDatosPago({ ...datosPago, idSocio, idTipoMembresia: planDisponible ? String(planSiguienteId) : planPropio });
  };

  const registrarPago = async (evento) => {
    evento.preventDefault();
    setGuardando(true);
    setMensaje(null);

    try {
      const cobro = await enviar(datosPago.idSocio, (clave) => pagosApi.renovar({
        idSocio: datosPago.idSocio,
        idTipoMembresia: Number(datosPago.idTipoMembresia),
        metodoPago: datosPago.metodoPago,
      }, clave));
      setDatosPago(pagoVacio);
      setDescuento(null);
      const conDescuento = cobro?.descuento != null && Number(cobro.descuento) > 0
        ? ` Se aplicó el descuento por racha: cobrado ${formatearMonto(cobro.total)} en vez de ${formatearMonto(cobro.precioLista)}.`
        : '';
      let conNumero = '';
      if (conFactura && cobro?.numeroFactura) {
        setFactura(cobro);
        setFacturaAbierta(true);
        conNumero = ` Factura ${cobro.numeroFactura} generada.`;
      }
      const hecho = cobro?.repetido
        ? 'Ese cobro ya estaba guardado: no se cobró otra vez. Si es un cobro nuevo, regístralo de nuevo.'
        : `Pago registrado y membresía renovada.${conNumero}${conDescuento}`;
      setMensaje({ tipo: 'exito', texto: hecho });
      // El cobro ya entró: si la lista no carga, no puede parecer que falló, o se cobraría otra vez.
      await cargarDatos().catch(() => setMensaje({
        tipo: 'exito', texto: `${hecho} La lista no se pudo actualizar. No hace falta repetirlo.`,
      }));
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo registrar el pago.' });
    } finally {
      setGuardando(false);
    }
  };

  const anular = async (motivo) => {
    await enviar(`anular-${porAnular.id}`, (clave) => pagosApi.anular(porAnular.id, motivo, clave));
    setPorAnular(null);
    setMensaje({ tipo: 'exito', texto: `Cobro de ${porAnular.socio} anulado. Ya no suma y la membresía que pagó quedó cancelada.` });
    await cargarDatos().catch(() => setMensaje({ tipo: 'exito', texto: 'Cobro anulado. La lista no se pudo actualizar.' }));
  };

  const pagosFiltrados = historialPagos.filter((pago) =>
    String(pago.socio || '').toLowerCase().includes(terminoBusqueda.toLowerCase().trim())
  );

  const resumenPagos = useMemo(() => resumirPagos(historialPagos), [historialPagos]);
  const socioSeleccionado = socios.find((socio) => String(socio.id) === datosPago.idSocio);
  const planSeleccionado = tiposMembresia.find((tipo) => String(tipo.id) === String(datosPago.idTipoMembresia));
  const descuentoRevisado = datosPago.idSocio && descuento?.idSocio === datosPago.idSocio ? descuento : null;
  const descuentoVisible = descuentoRevisado?.valor;
  const total = planSeleccionado && (descuentoVisible
    ? precioConDescuento(planSeleccionado.precio, descuentoVisible.porcentaje)
    : planSeleccionado.precio);
  const nombrePlanSiguiente = socioSeleccionado?.tipoMembresiaSiguiente
    || tiposMembresia.find((tipo) => String(tipo.id) === String(socioSeleccionado?.tipoMembresiaSiguienteId))?.nombre;

  const cargando = carga.estado === 'cargando';
  const nombreSocio = socioSeleccionado && `${socioSeleccionado.nombres || ''} ${socioSeleccionado.apellidos || ''}`.trim();

  return (
    <Pantalla>
      <Encabezado titulo="Renovaciones" detalle="Renueva planes y revisa los pagos de membresía.">
        <Boton icono={RefreshCw} onClick={actualizar}>Actualizar</Boton>
      </Encabezado>

      {mensaje ? (
        <div ref={refAviso} className="scroll-mt-20"><Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso></div>
      ) : carga.estado === 'error' && <Aviso tipo="error">No se pudieron cargar los pagos.</Aviso>}

      {puede('COBRAR') && <form onSubmit={registrarPago} className="renovar" aria-labelledby="renovar-titulo">
        <section className="pantalla-panel">
          <h3 id="renovar-titulo">Registrar pago</h3>
          <ol className="renovar-pasos">
            <Paso numero={1} listo={Boolean(datosPago.idSocio)}>
              {conBuscador ? (
                <BuscadorSocio
                  socios={socios}
                  valorId={datosPago.idSocio}
                  onSeleccionar={(socio) => elegirSocio(socio ? String(socio.id) : '')}
                  claseEtiqueta="block"
                />
              ) : (
                <Campo etiqueta="Socio" como="select" required value={datosPago.idSocio} onChange={(evento) => elegirSocio(evento.target.value)}>
                  <option value="">Selecciona socio</option>
                  {socios.map((socio) => (
                    <option key={socio.id} value={socio.id}>{socio.nombres} {socio.apellidos}</option>
                  ))}
                </Campo>
              )}
              {nombrePlanSiguiente && <p role="status" className="renovar-nota renovar-nota--aviso">El socio pidió cambiar a {nombrePlanSiguiente}</p>}
            </Paso>

            <Paso numero={2} listo={Boolean(planSeleccionado)}>
              <Campo etiqueta="Membresía" como="select" required value={datosPago.idTipoMembresia}
                onChange={(evento) => setDatosPago({ ...datosPago, idTipoMembresia: evento.target.value })}>
                <option value="">Selecciona plan</option>
                {tiposMembresia.map((tipo) => (
                  <option key={tipo.id} value={tipo.id}>{tipo.nombre} - {formatearMonto(tipo.precio)}</option>
                ))}
              </Campo>
            </Paso>

            <Paso numero={3} listo>
              <Opciones etiqueta="Método" visible opciones={metodosPago} valor={datosPago.metodoPago}
                onCambio={(metodoPago) => setDatosPago({ ...datosPago, metodoPago })} />
              <Campo etiqueta="Promoción" como="select" disabled value="">
                <option value="">Sin promociones disponibles</option>
              </Campo>
            </Paso>
          </ol>
        </section>

        <section className="pantalla-panel renovar-resumen" aria-labelledby="renovar-resumen">
          <h3 id="renovar-resumen">Revisa antes de guardar</h3>
          <dl>
            <div><dt>Socio</dt><dd>{nombreSocio || <Falta>Falta elegir</Falta>}</dd></div>
            <div><dt>Membresía</dt><dd>{planSeleccionado?.nombre || <Falta>Falta elegir</Falta>}</dd></div>
            <div><dt>Método</dt><dd>{datosPago.metodoPago}</dd></div>
            <div className="renovar-total"><dt>Total a cobrar</dt><dd>{planSeleccionado ? formatearMonto(total) : '—'}</dd></div>
          </dl>
          {descuentoVisible ? (
            <p role="status" aria-label="Descuento por racha" className="renovar-nota renovar-nota--ok">
              Descuento por racha: {descuentoVisible.porcentaje} % ({descuentoVisible.titulo}).
              {planSeleccionado && ` Se cobrará ${formatearMonto(total)} en vez de ${formatearMonto(planSeleccionado.precio)}.`}
            </p>
          ) : datosPago.idSocio && (!descuentoRevisado || descuentoRevisado.fallo) && (
            <p className="pantalla-nota">
              {descuentoRevisado ? 'No se pudo revisar si tiene descuento por racha. Si lo tiene, se aplica al guardar.' : 'Revisando si tiene descuento por racha…'}
            </p>
          )}
          <Boton
            type="submit"
            principal
            icono={Save}
            // El buscador deja escribir sin elegir a nadie: sin socio no hay a quién cobrar.
            disabled={guardando || (conBuscador && !datosPago.idSocio)}
          >
            {guardando ? 'Guardando...' : 'Guardar pago'}
          </Boton>
          {factura && (
            <FacturaMembresiaResumen
              factura={factura}
              formatearMonto={formatearMonto}
              onAbrir={() => setFacturaAbierta(true)}
            />
          )}
        </section>
      </form>}

      {mostrarTransferencias && puede('COBRAR') && <TransferenciasPendientes onAprobada={actualizar} />}

      <h3 className="renovar-subtitulo">Pagos de membresía</h3>
      <div className="renovar-cifras">
        <Resumen
          icon={DollarSign}
          title="Total recaudado"
          value={formatearMonto(resumenPagos.recaudado)}
          detail={`${resumenPagos.confirmados} ${resumenPagos.confirmados === 1 ? 'pago confirmado' : 'pagos confirmados'}`}
          cargando={cargando && !tiposMembresia.length}
        />
        {resumenPagos.pendientes > 0 && (
          <Resumen
            icon={Clock}
            title="Pendiente de confirmar"
            value={formatearMonto(resumenPagos.porConfirmar)}
            detail={`${resumenPagos.pendientes} ${resumenPagos.pendientes === 1 ? 'pago' : 'pagos'}`}
          />
        )}
        <Resumen icon={CreditCard} title="Planes activos" value={tiposMembresia.length} detail="Disponibles para renovar" cargando={cargando && !tiposMembresia.length} />
        <Resumen icon={User} title="Socios" value={socios.length} detail="Registrados" cargando={cargando && !tiposMembresia.length} />
      </div>
      <Filtros><Buscar etiqueta="Buscar por socio" valor={terminoBusqueda} onCambio={setTerminoBusqueda} /></Filtros>
      <Lista
        carga={carga}
        nombre="pagos"
        etiqueta="Pagos de membresía"
        columnas={[
          { id: 'socio', titulo: 'Socio', principal: true, ancho: '20%', celda: (pago) => <strong>{pago.socio}</strong> },
          { id: 'monto', titulo: 'Monto', celda: (pago) => <strong className="renovar-monto">{formatearMonto(pago.monto)}</strong> },
          { id: 'fecha', titulo: 'Fecha y hora', celda: (pago) => (pago.fechaTransaccion ? new Date(pago.fechaTransaccion).toLocaleString('es-NI') : 'N/A') },
          { id: 'metodo', titulo: 'Método', celda: (pago) => <span className="whitespace-nowrap">{pago.metodoPago}</span> },
          { id: 'estado', titulo: 'Estado', silueta: 'etiqueta', celda: (pago) => <EstadoPago pago={pago} /> },
          { id: 'cobro', titulo: 'Cobró', celda: (pago) => <span className="renovar-correo">{pago.cobradoPor || 'Sin registro'}</span> },
          ...(puedeAnular || facturaFiscal ? [{
            id: 'accion', titulo: 'Acciones', silueta: 'boton', celda: (pago) => (etiquetaEstadoPago(pago) !== 'Confirmado' ? '—' : (
              <span className="renovar-acciones">
                <BotonFacturaFiscal cobro={{ pagoId: pago.id }} de={`el cobro de ${pago.socio}`} />
                {puedeAnular && <Boton icono={Ban} aria-label={`Anular el cobro de ${pago.socio}`} onClick={() => setPorAnular(pago)}>Anular</Boton>}
              </span>
            )),
          }] : []),
        ]}
        filas={pagosFiltrados}
        total={historialPagos.length}
        vacio={{ icono: DollarSign, titulo: 'Todavía no hay pagos', detalle: 'Aquí se ven los pagos de membresía al registrarlos.' }}
        onQuitarFiltros={() => setTerminoBusqueda('')}
      />

      {porAnular && (
        <DialogoConfirmar
          titulo="Anular este cobro"
          mensaje={`${porAnular.socio}, ${formatearMonto(porAnular.monto)}. El cobro deja de sumar, la membresía que pagó se cancela y vuelve la que tenía antes, si sigue vigente. Queda registrado y no se puede deshacer.`}
          textoConfirmar="Anular cobro"
          campo={{ etiqueta: 'Motivo', minLength: 3, maxLength: 255, ayuda: 'Por ejemplo: se cobró el plan equivocado.' }}
          onConfirmar={anular}
          onCancelar={() => setPorAnular(null)}
        />
      )}

      {factura && facturaAbierta && (
        <FacturaMembresiaModal
          factura={factura}
          configuracion={configuracion}
          formatearMonto={formatearMonto}
          descargando={descargandoFactura}
          onClose={() => setFacturaAbierta(false)}
          onPrint={() => imprimirFacturaMembresia(factura, configuracion, formatearMonto)}
          onDownload={async () => {
            setDescargandoFactura(true);
            try {
              await descargarFacturaMembresiaPdf(factura, configuracion, formatearMonto);
            } finally {
              setDescargandoFactura(false);
            }
          }}
        />
      )}
    </Pantalla>
  );
};

/** Un paso del cobro: su número pasa a una marca cuando ya está completo. */
const Paso = ({ numero, listo, children }) => (
  <li>
    <span className={`renovar-numero ${listo ? 'es-listo' : ''}`} aria-hidden="true">{listo ? <Check size={16} strokeWidth={3} /> : numero}</span>
    <div>{children}</div>
  </li>
);

const EstadoPago = ({ pago }) => (
  <>
    <Estado>{etiquetaEstadoPago(pago)}</Estado>
    {pago.anuladoMotivo && <small className="renovar-motivo">{pago.anuladoMotivo}{pago.anuladoPor && ` · ${pago.anuladoPor}`}</small>}
  </>
);

const Falta = ({ children }) => <span className="renovar-falta">{children}</span>;

const Resumen = ({ icon: Icon, title, value, detail, cargando = false }) => (
  <div className="pantalla-panel renovar-cifra">
    <p className="renovar-cifra-titulo"><Icon size={18} aria-hidden="true" /> {title}</p>
    <strong>{cargando ? '…' : value}</strong>
    <small>{detail}</small>
  </div>
);

export default Pagos;
