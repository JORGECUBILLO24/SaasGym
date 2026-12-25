import { useCallback, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  CalendarClock,
  ChevronRight,
  CreditCard,
  DollarSign,
  MonitorSmartphone,
  QrCode,
  ShoppingCart,
  UserPlus,
  Users,
} from 'lucide-react';
import Avatar from '../../../components/Avatar';
import { AvisoCarga, ErrorCarga, Lista } from '../../../components/pantalla/Estados';
import { Boton, Encabezado, Estado, Pantalla } from '../../../components/pantalla/Pantalla';
import { formatearMoneda, useConfiguracionApp } from '../../../utils/configuracionApp';
import { useIncluye } from '../../../context/ModulosContext';
import { operacionApi } from '../../../services/api';
import { resumirPagos } from '../../../utils/pagos';
import { plural } from '../../../utils/textos';
import { useCarga } from '../../../utils/useCarga';
import './inicio.css';

const estadoInicialRecepcion = {
  sociosActivos: 0,
  membresiasActivas: 0,
  pagosRecientes: [],
  proximosVencimientos: [],
};

// "YYYY-MM-DD" con new Date() se interpreta como medianoche UTC y en Managua
// se muestra un día antes; se construye la fecha en hora local.
const fechaLocal = (fecha) => {
  const coincidencia = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(fecha));
  if (!coincidencia) return new Date(fecha);
  const [, anio, mes, dia] = coincidencia;
  return new Date(Number(anio), Number(mes) - 1, Number(dia));
};

const formatearFecha = (fecha) => {
  if (!fecha) return 'N/A';
  return fechaLocal(fecha).toLocaleDateString('es-NI');
};

const calcularDiasRestantes = (fecha) => {
  if (!fecha) return 'N/A';
  const hoy = new Date();
  hoy.setHours(0, 0, 0, 0);
  const vence = fechaLocal(fecha);
  const dias = Math.ceil((vence.getTime() - hoy.getTime()) / (1000 * 60 * 60 * 24));
  if (dias <= 0) return 'Hoy';
  return plural(dias, 'día', 'días');
};

// Lo que más se hace con alguien esperando: va primero y no depende de que carguen los datos.
const ACCIONES = [
  {
    ruta: '/recepcion/check-in',
    icono: QrCode,
    titulo: <>Registrar <span className="whitespace-nowrap">check-in</span></>,
    detalle: 'Valida membresías activas y registra la entrada al gimnasio.',
    dibujo: QrCode,
    principal: true,
  },
  {
    ruta: '/recepcion/registrar-socio',
    icono: UserPlus,
    titulo: 'Registrar socio',
    detalle: 'Crea el registro y asigna el plan de membresía correcto.',
    dibujo: MonitorSmartphone,
  },
  { ruta: '/recepcion/membresias/renovaciones', icono: CreditCard, titulo: 'Renovar membresía', detalle: 'Cobra y extiende el plan.' },
  { ruta: '/recepcion/tienda/ventas', icono: ShoppingCart, titulo: 'Vender productos', detalle: 'Abre la caja de la tienda.', modulo: 'TIENDA' },
];

const Inicio = () => {
  const navegar = useNavigate();
  const incluye = useIncluye();
  const configuracion = useConfiguracionApp();
  const formatearMonto = (valor) => formatearMoneda(valor, configuracion.currency);
  const [datosInicio, setDatosInicio] = useState(estadoInicialRecepcion);
  const cargar = useCallback(async () => {
    const datos = await operacionApi.inicioRecepcion();
    setDatosInicio({ ...estadoInicialRecepcion, ...datos });
  }, []);
  const carga = useCarga(cargar);
  const cargando = carga.estado === 'cargando';

  const pagosRecientes = datosInicio.pagosRecientes || [];
  const proximosVencimientos = datosInicio.proximosVencimientos || [];
  const { recaudado, confirmados, pendientes } = resumirPagos(pagosRecientes);
  const detallePagos = `${confirmados} ${confirmados === 1 ? 'confirmado' : 'confirmados'}${
    pendientes ? `, sin sumar ${pendientes} ${pendientes === 1 ? 'pendiente' : 'pendientes'}` : ''}`;

  const cifras = [
    { icono: DollarSign, titulo: 'Últimos 8 pagos', valor: formatearMonto(recaudado), detalle: detallePagos, ruta: '/recepcion/membresias/renovaciones' },
    { icono: CalendarClock, titulo: 'Vencimientos', valor: String(proximosVencimientos.length), detalle: 'Próximos días', ruta: '/recepcion/membresias/planes' },
    { icono: Users, titulo: 'Socios activos', valor: String(datosInicio.sociosActivos || 0), detalle: 'Con membresía activa', ruta: '/recepcion/registrar-socio' },
  ];

  const columnasPagos = [
    { id: 'socio', titulo: 'Socio', principal: true, ancho: '30%', celda: (pago) => <Persona nombre={pago.socio} /> },
    { id: 'membresia', titulo: 'Membresía', celda: (pago) => pago.membresia || pago.tipoMembresia || 'Pago registrado' },
    { id: 'monto', titulo: 'Monto', celda: (pago) => <strong className="recepcion-monto">{formatearMonto(pago.monto)}</strong> },
    { id: 'fecha', titulo: 'Fecha', celda: (pago) => formatearFecha(pago.fechaTransaccion) },
    { id: 'estado', titulo: 'Estado', silueta: 'etiqueta', celda: (pago) => <Estado>{pago.estado || 'Sin estado'}</Estado> },
  ];

  return (
    <Pantalla>
      <Encabezado
        titulo="Flujo rápido para acceso, caja y socios"
        detalle="Ten a mano check-in, pagos, vencimientos y registro sin perder tiempo entre pantallas."
      />

      <div role="group" aria-label="Acciones frecuentes" className="recepcion-acciones">
        {ACCIONES.filter(({ modulo }) => incluye(modulo)).map(({ ruta, icono: Icono, titulo, detalle, dibujo: Dibujo, principal }) => (
          <button key={ruta} type="button" onClick={() => navegar(ruta)} className={`recepcion-accion ${principal ? 'recepcion-accion--principal' : ''}`}>
            <Icono size={26} className="recepcion-accion-icono" aria-hidden="true" />
            <span>
              <strong>{titulo}</strong>
              <small>{detalle}</small>
            </span>
            {Dibujo && <Dibujo size={72} strokeWidth={1} className="recepcion-accion-dibujo" aria-hidden="true" />}
          </button>
        ))}
      </div>

      {carga.estado === 'error' ? (
        <div className="pantalla-panel">
          <ErrorCarga titulo="No se pudo cargar el resumen de recepción" detalle={carga.detalle} onReintentar={carga.reintentar} />
        </div>
      ) : (
        <>
          <section className="pantalla-panel" aria-labelledby="recepcion-vencimientos" aria-busy={cargando}>
            <div className="recepcion-titulo">
              <h3 id="recepcion-vencimientos">Próximos vencimientos</h3>
              <Boton onClick={() => navegar('/recepcion/membresias/planes')}>Ver vencimientos <ChevronRight size={16} aria-hidden="true" /></Boton>
            </div>
            {cargando ? (
              <>
                <AvisoCarga>Cargando el resumen…</AvisoCarga>
                <p className="recepcion-nada" aria-hidden="true">…</p>
              </>
            ) : proximosVencimientos.length === 0 ? (
              <p className="recepcion-nada">No hay vencimientos próximos.</p>
            ) : (
              <ul className="recepcion-vencimientos">
                {proximosVencimientos.map((vencimiento) => (
                  <li key={vencimiento.id}>
                    <Persona nombre={vencimiento.socio} detalle={`${vencimiento.tipoMembresia} · vence el ${formatearFecha(vencimiento.fechaVencimiento)}`} />
                    <strong className="recepcion-dias"><span className="sr-only">Días restantes: </span>{calcularDiasRestantes(vencimiento.fechaVencimiento)}</strong>
                  </li>
                ))}
              </ul>
            )}
            {!cargando && pendientes > 0 && (
              <button type="button" className="recepcion-pendiente" onClick={() => navegar('/recepcion/membresias/planes')}>
                <span>{plural(pendientes, 'pago sin confirmar', 'pagos sin confirmar')} entre los últimos 8</span>
                <ChevronRight size={18} aria-hidden="true" />
              </button>
            )}
          </section>

          <section aria-label="Números" className="recepcion-cifras">
            {cifras.map(({ icono: Icono, titulo, valor, detalle, ruta }) => (
              <button key={titulo} type="button" className="recepcion-cifra" onClick={() => navegar(ruta)}>
                <span className="recepcion-cifra-titulo"><Icono size={18} aria-hidden="true" /> {titulo}</span>
                <strong>{cargando ? '…' : valor}</strong>
                <small>{cargando ? 'Cargando' : detalle}</small>
              </button>
            ))}
          </section>

          <div>
            <div className="recepcion-titulo">
              <h3>Pagos recientes</h3>
              <Boton onClick={() => navegar('/recepcion/membresias/renovaciones')}>Ver todos los pagos <ChevronRight size={16} aria-hidden="true" /></Boton>
            </div>
            <Lista
              carga={carga}
              nombre="pagos"
              etiqueta="Pagos recientes"
              columnas={columnasPagos}
              filas={pagosRecientes}
              total={pagosRecientes.length}
              vacio={{ icono: DollarSign, titulo: 'No hay pagos registrados.' }}
            />
          </div>
        </>
      )}
    </Pantalla>
  );
};

const Persona = ({ nombre, detalle }) => (
  <span className="recepcion-persona">
    <span aria-hidden="true"><Avatar nombre={nombre} respaldo="SO" tamano={36} /></span>
    <span>
      <strong>{nombre}</strong>
      {detalle && <small>{detalle}</small>}
    </span>
  </span>
);

export default Inicio;
