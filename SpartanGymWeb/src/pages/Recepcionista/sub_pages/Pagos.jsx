import { useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  Calendar,
  CheckCircle2,
  Clock,
  CreditCard,
  DollarSign,
  PlusCircle,
  RefreshCw,
  Save,
  Search,
  User,
} from 'lucide-react';
import { membresiasApi, operacionApi, pagosApi, sociosApi } from '../../../services/api';
import TransferenciasPendientes from '../../../components/TransferenciasPendientes';
import BuscadorSocio from '../../../components/BuscadorSocio';
import {
  FacturaMembresiaModal,
  FacturaMembresiaResumen,
  descargarFacturaMembresiaPdf,
  imprimirFacturaMembresia,
} from '../../../components/FacturaMembresia';
import { formatearMoneda, useConfiguracionApp } from '../../../utils/configuracionApp';
import { etiquetaEstadoPago, resumirPagos } from '../../../utils/pagos';
import { useEnvios } from '../../../utils/envios';
import { useALaVista } from '../../../utils/useALaVista';

const pagoVacio = {
  idSocio: '',
  idTipoMembresia: '',
  metodoPago: 'Efectivo',
};

const metodosPago = ['Efectivo', 'Tarjeta', 'Transferencia'];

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
const Pagos = ({ mostrarTransferencias = true, conBuscador = false, conFactura = false }) => {
  const [historialPagos, setHistorialPagos] = useState([]);
  const enviar = useEnvios('cobros');
  const [socios, setSocios] = useState([]);
  const [tiposMembresia, setTiposMembresia] = useState([]);
  const [datosPago, setDatosPago] = useState(pagoVacio);
  const [terminoBusqueda, setTerminoBusqueda] = useState('');
  const [guardando, setGuardando] = useState(false);
  const [mensaje, setMensaje] = useState(null);
  const refAviso = useALaVista(mensaje);
  const [descuento, setDescuento] = useState(null);
  const [factura, setFactura] = useState(null);
  const [facturaAbierta, setFacturaAbierta] = useState(false);
  const [descargandoFactura, setDescargandoFactura] = useState(false);
  const configuracion = useConfiguracionApp();
  const formatearMonto = (valor) => formatearMoneda(valor, configuracion.currency);

  const cargarDatos = async () => {
    const [pagos, sociosData, tipos] = await Promise.all([
      operacionApi.pagos(),
      sociosApi.listar(),
      membresiasApi.tipos(),
    ]);
    setHistorialPagos(pagos);
    setSocios(sociosData);
    setTiposMembresia(tipos);
  };

  useEffect(() => {
    Promise.resolve()
      .then(cargarDatos)
      .catch(() => {
        setMensaje({ tipo: 'error', texto: 'No se pudieron cargar los pagos.' });
      });
  }, []);

  // Al elegir socio, recepción ve si su racha le da descuento antes de cobrar.
  useEffect(() => {
    if (!datosPago.idSocio) return undefined;
    let vigente = true;
    sociosApi.ficha(datosPago.idSocio)
      .then((ficha) => { if (vigente) setDescuento(descuentoDeRacha(ficha?.racha)); })
      .catch(() => { if (vigente) setDescuento(null); });
    return () => { vigente = false; };
  }, [datosPago.idSocio]);

  const actualizar = () => cargarDatos()
    .catch(() => setMensaje({ tipo: 'error', texto: 'No se pudieron actualizar los pagos.' }));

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

  const pagosFiltrados = historialPagos.filter((pago) =>
    String(pago.socio || '').toLowerCase().includes(terminoBusqueda.toLowerCase().trim())
  );

  const resumenPagos = useMemo(() => resumirPagos(historialPagos), [historialPagos]);
  const socioSeleccionado = socios.find((socio) => String(socio.id) === datosPago.idSocio);
  const planSeleccionado = tiposMembresia.find((tipo) => String(tipo.id) === String(datosPago.idTipoMembresia));
  const descuentoVisible = datosPago.idSocio ? descuento : null;
  const nombrePlanSiguiente = socioSeleccionado?.tipoMembresiaSiguiente
    || tiposMembresia.find((tipo) => String(tipo.id) === String(socioSeleccionado?.tipoMembresiaSiguienteId))?.nombre;

  return (
    <div className="workspace-page">
      <div className="flex flex-col items-start justify-between gap-4 rounded-2xl border border-white/5 bg-[#111111] p-4 sm:flex-row sm:items-center">
        <div>
          <h2 className="text-xl font-bold text-white">Renovaciones</h2>
          <p className="text-sm text-gray-400">Renueva planes y revisa los pagos de membresía.</p>
        </div>
        <button
          type="button"
          onClick={actualizar}
          className="inline-flex items-center gap-2 rounded-xl border border-white/10 bg-[#050505] px-4 py-2 text-sm font-bold text-gray-300 hover:bg-white/5"
        >
          <RefreshCw size={15} />
          Actualizar
        </button>
      </div>

      {mostrarTransferencias && <TransferenciasPendientes onAprobada={actualizar} />}

      <div className="workspace-grid--cards">
        <Resumen
          icon={DollarSign}
          title="Total recaudado"
          value={formatearMonto(resumenPagos.recaudado)}
          detail={`${resumenPagos.confirmados} ${resumenPagos.confirmados === 1 ? 'pago confirmado' : 'pagos confirmados'}`}
        />
        {resumenPagos.pendientes > 0 && (
          <Resumen
            icon={Clock}
            title="Pendiente de confirmar"
            value={formatearMonto(resumenPagos.porConfirmar)}
            detail={`${resumenPagos.pendientes} ${resumenPagos.pendientes === 1 ? 'pago' : 'pagos'}`}
          />
        )}
        <Resumen icon={CreditCard} title="Planes activos" value={tiposMembresia.length} detail="Disponibles para renovar" />
        <Resumen icon={User} title="Socios" value={socios.length} detail="Registrados" />
      </div>

      {mensaje && (
        <div ref={refAviso} className="scroll-mt-20">
          <div className={`flex items-center gap-2 rounded-xl border p-3 text-xs font-bold ${
            mensaje.tipo === 'exito'
              ? 'border-green-500/20 bg-green-500/10 text-green-400'
              : 'border-error/30 bg-error/10 text-error'
          }`}>
            {mensaje.tipo === 'exito' ? <CheckCircle2 size={15} /> : <AlertCircle size={15} />}
            {mensaje.texto}
          </div>
        </div>
      )}

      <div className="workspace-grid workspace-grid--split-wide">
        <section className="rounded-2xl border border-white/5 bg-[#111111] p-5 shadow-lg">
          <div className="mb-6 flex flex-col items-stretch justify-between gap-4 md:flex-row md:items-center">
            <div className="flex items-center gap-3 text-white">
              <DollarSign className="text-red-500" size={20} />
              <h3 className="font-bold">Pagos de membresía</h3>
            </div>

            <div className="relative flex-1 md:max-w-xs">
              <Search className="absolute left-3 top-2.5 text-gray-500" size={16} />
              <input
                type="text"
                aria-label="Buscar por socio" placeholder="Buscar por socio..."
                value={terminoBusqueda}
                onChange={(evento) => setTerminoBusqueda(evento.target.value)}
                className="w-full rounded-xl border border-white/10 bg-[#050505] py-2 pl-9 pr-4 text-sm text-white outline-none transition-colors focus:border-red-500/50"
              />
            </div>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full whitespace-nowrap text-left text-sm">
              <thead>
                <tr className="border-b border-white/5 text-gray-500">
                  <th className="pb-3 pr-4 font-medium">Socio</th>
                  <th className="pb-3 pr-4 font-medium">Monto</th>
                  <th className="pb-3 pr-4 font-medium">Fecha y hora</th>
                  <th className="pb-3 pr-4 font-medium">Método</th>
                  <th className="pb-3 font-medium">Estado</th>
                </tr>
              </thead>
              <tbody>
                {pagosFiltrados.map((pago) => (
                  <tr key={pago.id} className="border-b border-white/5 transition-colors last:border-0 hover:bg-white/5">
                    <td className="py-3.5 pr-4">
                      <span className="workspace-table-cell-content">
                      <span className="flex h-8 w-8 items-center justify-center rounded-full bg-[#2a0808] text-red-500">
                        <User size={14} />
                      </span>
                      <span className="font-medium text-white">{pago.socio}</span>
                      </span>
                    </td>
                    <td className="py-3.5 pr-4 font-bold text-white">{formatearMonto(pago.monto)}</td>
                    <td className="py-3.5 pr-4 text-gray-400">
                      <span className="inline-flex items-center gap-1.5">
                        <Calendar size={12} className="text-gray-600" />
                        {pago.fechaTransaccion ? new Date(pago.fechaTransaccion).toLocaleString('es-NI') : 'N/A'}
                      </span>
                    </td>
                    <td className="py-3.5 pr-4 text-gray-400">{pago.metodoPago}</td>
                    <td className="py-3.5"><EstadoPago pago={pago} /></td>
                  </tr>
                ))}
                {!pagosFiltrados.length && (
                  <tr>
                    <td colSpan="5" className="py-10 text-center text-sm font-medium text-gray-500">
                      No hay pagos para esta búsqueda.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </section>

        <form onSubmit={registrarPago} className="h-fit rounded-2xl border border-white/5 bg-[#111111] p-5 shadow-lg">
          <div className="mb-5 flex items-center gap-3">
            <PlusCircle className="text-red-500" size={22} />
            <h3 className="font-black text-white">Registrar pago</h3>
          </div>

          <div className="space-y-4">
            {conBuscador ? (
              <BuscadorSocio
                socios={socios}
                valorId={datosPago.idSocio}
                onSeleccionar={(socio) => elegirSocio(socio ? String(socio.id) : '')}
                claseEtiqueta="mb-2 block text-xs font-bold uppercase text-gray-500"
              />
            ) : (
              <label className="block">
                <span className="mb-2 block text-xs font-bold uppercase text-gray-500">Socio</span>
                <select
                  required
                  value={datosPago.idSocio}
                  onChange={(evento) => elegirSocio(evento.target.value)}
                  className="w-full rounded-xl border border-white/10 bg-[#050505] px-4 py-3 text-sm text-white outline-none focus:border-red-600"
                >
                  <option value="">Selecciona socio</option>
                  {socios.map((socio) => (
                    <option key={socio.id} value={socio.id}>{socio.nombres} {socio.apellidos}</option>
                  ))}
                </select>
              </label>
            )}

            {nombrePlanSiguiente && (
              <p role="status" className="rounded-xl border border-amber-500/20 bg-amber-500/10 px-3 py-2 text-xs font-bold text-amber-300">
                El socio pidió cambiar a {nombrePlanSiguiente}
              </p>
            )}

            <label className="block">
              <span className="mb-2 block text-xs font-bold uppercase text-gray-500">Membresía</span>
              <select
                required
                value={datosPago.idTipoMembresia}
                onChange={(evento) => setDatosPago({ ...datosPago, idTipoMembresia: evento.target.value })}
                className="w-full rounded-xl border border-white/10 bg-[#050505] px-4 py-3 text-sm text-white outline-none focus:border-red-600"
              >
                <option value="">Selecciona plan</option>
                {tiposMembresia.map((tipo) => (
                  <option key={tipo.id} value={tipo.id}>{tipo.nombre} - {formatearMonto(tipo.precio)}</option>
                ))}
              </select>
            </label>

            {descuentoVisible && (
              <p role="status" aria-label="Descuento por racha" className="rounded-xl border border-green-500/20 bg-green-500/10 px-3 py-2 text-xs font-bold text-green-300">
                Descuento por racha: {descuentoVisible.porcentaje} % ({descuentoVisible.titulo}).
                {planSeleccionado && ` Se cobrará ${formatearMonto(precioConDescuento(planSeleccionado.precio, descuentoVisible.porcentaje))} en vez de ${formatearMonto(planSeleccionado.precio)}.`}
              </p>
            )}

            <label className="block">
              <span className="mb-2 block text-xs font-bold uppercase text-gray-500">Método</span>
              <select
                value={datosPago.metodoPago}
                onChange={(evento) => setDatosPago({ ...datosPago, metodoPago: evento.target.value })}
                className="w-full rounded-xl border border-white/10 bg-[#050505] px-4 py-3 text-sm text-white outline-none focus:border-red-600"
              >
                {metodosPago.map((metodo) => <option key={metodo} value={metodo}>{metodo}</option>)}
              </select>
            </label>

            <label className="block">
              <span className="mb-2 block text-xs font-bold uppercase text-gray-500">Promoción</span>
              <select disabled value="" className="w-full rounded-xl border border-white/10 bg-[#050505] px-4 py-3 text-sm text-gray-500">
                <option value="">Sin promociones disponibles</option>
              </select>
            </label>
          </div>

          <button
            type="submit"
            // El buscador deja escribir sin elegir a nadie: sin socio no hay a quién cobrar.
            disabled={guardando || (conBuscador && !datosPago.idSocio)}
            className="mt-6 flex w-full items-center justify-center gap-2 rounded-xl bg-red-600 py-3 text-sm font-black uppercase tracking-wide text-white transition-all hover:bg-red-700 disabled:cursor-wait disabled:opacity-60"
          >
            <Save size={18} />
            {guardando ? 'Guardando...' : 'Guardar pago'}
          </button>

          {factura && (
            <FacturaMembresiaResumen
              factura={factura}
              formatearMonto={formatearMonto}
              onAbrir={() => setFacturaAbierta(true)}
            />
          )}
        </form>
      </div>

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
    </div>
  );
};

const COLOR_ESTADO = {
  Confirmado: 'border-green-500/20 bg-green-500/10 text-green-400',
  Pendiente: 'border-amber-500/20 bg-amber-500/10 text-amber-300',
};

const EstadoPago = ({ pago }) => {
  const etiqueta = etiquetaEstadoPago(pago);
  return (
    <span className={`inline-flex rounded-full border px-2.5 py-1 text-xs font-bold ${COLOR_ESTADO[etiqueta] || 'border-white/10 text-gray-400'}`}>
      {etiqueta}
    </span>
  );
};

const Resumen = ({ icon: Icon, title, value, detail }) => (
  <div className="flex items-center justify-between rounded-2xl border border-white/5 bg-[#111111] p-5">
    <div>
      <span className="text-xs font-bold uppercase tracking-wider text-gray-400">{title}</span>
      <h3 className="mt-1 text-2xl font-black text-white">{value}</h3>
      <p className="mt-2 text-xs text-gray-500">{detail}</p>
    </div>
    <div className="rounded-xl border border-red-500/10 bg-red-500/10 p-4 text-red-500">
      <Icon size={24} />
    </div>
  </div>
);

export default Pagos;
