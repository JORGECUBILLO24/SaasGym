import { useEffect, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import {
  ArrowDownRight,
  ArrowUpRight,
  Calendar,
  ChevronRight,
  ClipboardList,
  DollarSign,
  Landmark,
  Package,
  ShoppingBag,
  TrendingUp,
  UserCheck,
  Users,
} from 'lucide-react';

import CompararSucursales from '../../../components/CompararSucursales';
import { useSucursalElegida, useSucursalGlobal } from '../../../context/SucursalContext';
import { formatearMoneda, obtenerNombreGimnasio, useConfiguracionApp } from '../../../utils/configuracionApp';
import { existenciaDe, productosEnAlerta } from '../../../utils/alertaStock';
import { inventarioApi, operacionApi, personalApi, reportesApi, sucursalesApi } from '../../../services/api';
import { plural } from '../../../utils/textos';

// La API devuelve hasta 8 vencimientos de los próximos 15 días.
const MAXIMO_VENCIMIENTOS = 8;
/** Lo más urgente de cada lista; el resto está a un toque. */
const MAXIMO_VISIBLE = 4;

// "YYYY-MM-DD" con new Date() se interpreta como medianoche UTC y en Managua
// se muestra un día antes; se construye la fecha en hora local.
const fechaLocal = (fecha) => {
  const coincidencia = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(fecha));
  if (!coincidencia) return new Date(fecha);
  const [, anio, mes, dia] = coincidencia;
  return new Date(Number(anio), Number(mes) - 1, Number(dia));
};

const diasRestantes = (fecha) => {
  if (!fecha) return '';
  const hoy = new Date();
  hoy.setHours(0, 0, 0, 0);
  const dias = Math.ceil((fechaLocal(fecha).getTime() - hoy.getTime()) / (1000 * 60 * 60 * 24));
  if (dias <= 0) return 'Vence hoy';
  return dias === 1 ? 'Mañana' : `En ${plural(dias, 'día', 'días')}`;
};

// "vs 1–21 nov.": el mismo tramo del mes anterior con el que se compara.
const textoTramo = (inicio, fin) => {
  if (!inicio || !fin) return '';
  const desde = fechaLocal(inicio);
  const hasta = fechaLocal(fin);
  const mes = new Intl.DateTimeFormat('es', { month: 'short' }).format(hasta);
  return `vs ${desde.getDate()}–${hasta.getDate()} ${mes}`;
};

const estadoInicialAdmin = {
  sociosActivos: 0,
  sociosRegistrados: 0,
  ingresosMes: 0,
  margenMes: 0,
  rendimiento: {
    variacion: null,
    inicioTramoAnterior: null,
    finTramoAnterior: null,
    tasaRenovacion: null,
    sociosConVencimiento: 0,
    sociosRenovados: 0,
  },
  transferenciasPorValidar: 0,
  pedidosPorRetirar: 0,
  personalActivo: 0,
  vencimientos: [],
  stockBajo: [],
  sucursales: [],
};

const Inicio = () => {
  const navegar = useNavigate();
  // Con una sucursal elegida, el personal, los vencimientos y el inventario siguen siendo de todas:
  // la API no los filtra. Se dice en cada bloque para no mezclar cifras.
  const { unaSucursal = false } = useOutletContext() || {};
  const alcance = unaSucursal ? 'Todas las sucursales' : '';
  const sucursalElegida = useSucursalElegida();
  const configuracion = useConfiguracionApp();
  const nombreGimnasio = obtenerNombreGimnasio(configuracion);
  const formatearMonto = (valor) => formatearMoneda(valor, configuracion.currency);
  const [resumenAdmin, setResumenAdmin] = useState(estadoInicialAdmin);
  // Qué peticiones fallaron: una tarjeta cuyo dato no llegó dice "No se pudo cargar" y deja
  // reintentar; nunca muestra un 0 que parezca un dato real.
  const [fallos, setFallos] = useState({});
  const [cargando, setCargando] = useState(true);
  const [intento, setIntento] = useState(0);
  const reintentar = () => {
    setCargando(true);
    setIntento((n) => n + 1);
  };

  useEffect(() => {
    let vigente = true;
    Promise.allSettled([
      reportesApi.resumen(),
      personalApi.listar(),
      inventarioApi.listar(),
      operacionApi.inicioRecepcion(),
      sucursalesApi.listar(),
      reportesApi.inicio(),
    ]).then(([reporte, personal, inventario, recepcion, sucursales, inicioMes]) => {
      if (!vigente) return;
      const reporteDatos = reporte.status === 'fulfilled' ? reporte.value : {};
      const mesDatos = inicioMes.status === 'fulfilled' ? inicioMes.value : {};
      const personalDatos = personal.status === 'fulfilled' ? personal.value : [];
      const inventarioDatos = inventario.status === 'fulfilled' ? inventario.value : [];
      const recepcionDatos = recepcion.status === 'fulfilled' ? recepcion.value : {};
      const sucursalesDatos = sucursales.status === 'fulfilled' ? sucursales.value : [];

      setResumenAdmin({
        // Socios con membresía vigente, no todos los registrados (eso es totalSocios).
        // El inicio de recepción da el mismo conteo y sirve de respaldo solo si el reporte no respondió:
        // un 0 real del reporte no debe reemplazarse.
        sociosActivos: Number(reporteDatos.membresiasActivas ?? recepcionDatos.membresiasActivas ?? 0),
        sociosRegistrados: Number(reporteDatos.totalSocios ?? 0),
        // Solo el mes en curso del gimnasio; el total histórico queda en Reportes.
        ingresosMes: Number(mesDatos.ingresosMes || 0),
        margenMes: Number(mesDatos.margenMes || 0),
        rendimiento: {
          variacion: mesDatos.variacionIngresos ?? null,
          inicioTramoAnterior: mesDatos.inicioTramoAnterior ?? null,
          finTramoAnterior: mesDatos.finTramoAnterior ?? null,
          tasaRenovacion: mesDatos.tasaRenovacion ?? null,
          sociosConVencimiento: Number(mesDatos.sociosConVencimiento || 0),
          sociosRenovados: Number(mesDatos.sociosRenovados || 0),
        },
        transferenciasPorValidar: Number(mesDatos.transferenciasPorValidar || 0),
        pedidosPorRetirar: Number(mesDatos.pedidosPorRetirar || 0),
        personalActivo: personalDatos.filter((persona) => persona.activo).length,
        vencimientos: recepcionDatos.proximosVencimientos || [],
        stockBajo: productosEnAlerta(inventarioDatos),
        sucursales: sucursalesDatos,
      });
      setFallos({
        reporte: reporte.status !== 'fulfilled',
        // Los socios activos también salen del inicio de recepción: solo falla si fallaron los dos.
        sociosActivos: reporte.status !== 'fulfilled' && recepcion.status !== 'fulfilled',
        personal: personal.status !== 'fulfilled',
        inventario: inventario.status !== 'fulfilled',
        recepcion: recepcion.status !== 'fulfilled',
        inicioMes: inicioMes.status !== 'fulfilled',
      });
      setCargando(false);
    });
    return () => {
      vigente = false;
    };
  }, [intento]);

  const totalVencimientos = resumenAdmin.vencimientos.length;
  const sucursalDe = (producto) => String(producto.sucursal?.id || producto.sucursalId || '');
  const nombresSucursal = Object.fromEntries(resumenAdmin.sucursales.map((sucursal) => [sucursal.id, sucursal.nombre]));
  const stockBajo = resumenAdmin.stockBajo.filter((producto) => !sucursalElegida || sucursalDe(producto) === sucursalElegida);
  const totalStockBajo = stockBajo.length;
  const stockPorSucursal = fallos.inventario ? null : resumenAdmin.stockBajo.reduce((cuenta, producto) => (
    { ...cuenta, [sucursalDe(producto)]: (cuenta[sucursalDe(producto)] || 0) + 1 }), {});

  return (
    <div className="inicio-admin workspace-page min-h-full w-full text-white">
      <h2 className="text-xl font-black leading-tight text-white sm:text-2xl">Operación de {nombreGimnasio}</h2>

      <BloquePendientes
        falla={fallos.inicioMes}
        cargando={cargando}
        onReintentar={reintentar}
        pendientes={[
          {
            id: 'transferencias',
            etiqueta: 'Transferencias por validar',
            cantidad: resumenAdmin.transferenciasPorValidar,
            icono: Landmark,
            onAbrir: () => navegar('/admin/membresias/transferencias'),
          },
          {
            id: 'pedidos',
            etiqueta: 'Pedidos de la app por retirar',
            cantidad: resumenAdmin.pedidosPorRetirar,
            icono: ShoppingBag,
            onAbrir: () => navegar('/admin/tienda/pedidos'),
          },
        ]}
      />

      <div className="grid gap-4 lg:grid-cols-2">
        <ListaAtencion
          titulo="Membresías por vencer"
          detalle={['Próximos 15 días', alcance].filter(Boolean).join(' · ')}
          cantidad={totalVencimientos >= MAXIMO_VENCIMIENTOS ? `${totalVencimientos}+` : totalVencimientos}
          icono={Calendar}
          vacio="Ninguna membresía vence en los próximos 15 días."
          falla={fallos.recepcion}
          cargando={cargando}
          onReintentar={reintentar}
          accion="Ir a membresías"
          onAccion={() => navegar('/admin/membresias/planes')}
          elementos={resumenAdmin.vencimientos.slice(0, MAXIMO_VISIBLE).map((vencimiento) => ({
            id: vencimiento.id,
            principal: vencimiento.socio,
            secundario: vencimiento.tipoMembresia,
            valor: diasRestantes(vencimiento.fechaVencimiento),
          }))}
          extra={totalVencimientos > MAXIMO_VISIBLE ? 'Hay más en Membresías' : ''}
        />
        <ListaAtencion
          titulo="Productos por reponer"
          detalle="Con stock bajo"
          cantidad={totalStockBajo}
          icono={Package}
          vacio="No hay productos con stock bajo."
          falla={fallos.inventario}
          cargando={cargando}
          onReintentar={reintentar}
          accion="Ir a inventario"
          onAccion={() => navegar('/admin/tienda/inventario')}
          elementos={stockBajo.slice(0, MAXIMO_VISIBLE).map((producto) => ({
            id: producto.id,
            principal: producto.nombre,
            secundario: nombresSucursal[producto.sucursalId] || producto.sucursal?.nombre || producto.categoria || '',
            valor: `${existenciaDe(producto)} ${!producto.unidad || producto.unidad === 'unidad' ? 'unid.' : producto.unidad}`,
          }))}
          extra={totalStockBajo > MAXIMO_VISIBLE ? `y ${totalStockBajo - MAXIMO_VISIBLE} más` : ''}
        />
      </div>

      <div className="inicio-cifras">
        <TarjetaIndicador
          titulo="Ingresos mes"
          valor={formatearMonto(resumenAdmin.ingresosMes)}
          // Sin ingresos no hay margen que calcular: "0%" se leería como un dato real.
          detalle={resumenAdmin.ingresosMes > 0 ? `${resumenAdmin.margenMes}% margen del mes` : '— margen del mes'}
          falla={fallos.inicioMes}
          cargando={cargando}
          onReintentar={reintentar}
          icono={DollarSign}
        />
        <TarjetaRendimiento
          {...resumenAdmin.rendimiento}
          falla={fallos.inicioMes}
          cargando={cargando}
          onReintentar={reintentar}
        />
        <TarjetaIndicador
          titulo="Socios activos"
          valor={resumenAdmin.sociosActivos}
          detalle={resumenAdmin.sociosRegistrados > 0
            ? `De ${resumenAdmin.sociosRegistrados} registrados`
            : 'Con membresía vigente'}
          falla={fallos.sociosActivos}
          cargando={cargando}
          onReintentar={reintentar}
          icono={Users}
        />
        <TarjetaIndicador
          titulo="Personal"
          valor={resumenAdmin.personalActivo}
          detalle={['Cuentas activas', alcance].filter(Boolean).join(' · ')}
          falla={fallos.personal}
          cargando={cargando}
          onReintentar={reintentar}
          icono={UserCheck}
        />
      </div>

      {!cargando && !unaSucursal && resumenAdmin.sucursales.length > 1 && (
        <Comparacion sucursales={resumenAdmin.sucursales} stockBajo={stockPorSucursal} formatearMonto={formatearMonto} />
      )}
    </div>
  );
};

const Comparacion = (props) => {
  const { setSucursalActivaId } = useSucursalGlobal();
  return <CompararSucursales {...props} onElegir={(id) => setSucursalActivaId(String(id))} />;
};

const BotonReintentar = ({ onClick, className = '' }) => (
  <button
    type="button"
    onClick={onClick}
    className={`min-h-11 rounded-md border border-white/15 bg-white/[0.05] px-3 text-xs font-black uppercase text-white transition-colors hover:border-red-600 hover:bg-red-600 ${className}`}
  >
    Reintentar
  </button>
);

const Cifra = ({ titulo, icono: Icono, falla, cargando, onReintentar, children, ...resto }) => (
  <article className="tarjeta-indicador inicio-cifra rounded-xl border border-white/5 bg-[#090909] p-4 shadow-xl" {...resto}>
    <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-gray-500">
      <Icono size={16} className="shrink-0" aria-hidden="true" />
      {titulo}
    </p>
    {cargando ? (
      <p className="inicio-cifra__valor text-gray-600" role="status" aria-label="Cargando">…</p>
    ) : falla ? (
      <div role="alert">
        <p className="mt-2 text-sm font-black leading-tight text-error">No se pudo cargar</p>
        <BotonReintentar onClick={onReintentar} className="mt-2" />
      </div>
    ) : children}
  </article>
);

const TarjetaIndicador = ({ titulo, valor, detalle, ...cifra }) => (
  <Cifra titulo={titulo} {...cifra}>
    <p className="inicio-cifra__valor">{valor}</p>
    <p className="mt-1 text-xs font-bold text-gray-500">{detalle}</p>
  </Cifra>
);

// Ingresos de lo que va del mes contra el mismo tramo del mes anterior, y renovación de 30 días.
const TarjetaRendimiento = ({
  variacion,
  inicioTramoAnterior,
  finTramoAnterior,
  tasaRenovacion,
  sociosConVencimiento,
  sociosRenovados,
  ...cifra
}) => {
  const sube = variacion != null && variacion > 0;
  const baja = variacion != null && variacion < 0;
  const Flecha = baja ? ArrowDownRight : ArrowUpRight;
  const tramo = textoTramo(inicioTramoAnterior, finTramoAnterior);
  return (
    <Cifra titulo="Rendimiento" icono={TrendingUp} role="region" aria-label="Rendimiento" {...cifra}>
      {variacion == null ? (
        <p className="mt-2 text-sm font-black leading-tight text-gray-400">Sin datos del mes anterior</p>
      ) : (
        <>
          <p className={`inicio-cifra__valor ${sube ? 'text-ok' : baja ? 'text-aviso' : 'text-white'}`}>
            <span className="sr-only">{`Ingresos ${sube ? 'suben' : baja ? 'bajan' : 'sin cambio'} ${Math.abs(variacion)} %`}</span>
            <span aria-hidden="true" className="inline-flex items-center gap-0.5">
              {(sube || baja) && <Flecha size={20} />}
              {sube ? '+' : baja ? '−' : ''}{Math.abs(variacion)}%
            </span>
          </p>
          <p className="mt-1 text-xs font-bold text-gray-500">{tramo ? `Ingresos ${tramo}` : 'Ingresos'}</p>
        </>
      )}
      <p className="mt-1 text-xs font-bold text-gray-500">
        {tasaRenovacion == null
          ? 'Renovación 30 días: nadie venció'
          : `Renovación 30 días: ${tasaRenovacion}% (${sociosRenovados} de ${sociosConVencimiento})`}
      </p>
    </Cifra>
  );
};

// Lo que espera a recepción. Con 0 dice "Todo al día" en vez de esconderse.
const BloquePendientes = ({ pendientes, falla, cargando, onReintentar }) => (
  <section className="rounded-2xl border border-white/10 bg-[#090909] p-4 shadow-xl sm:p-5" aria-label="Pendientes">
    <h2 className="mb-3 flex items-center gap-2 text-base font-bold text-white">
      <ClipboardList size={16} className="text-red-500" aria-hidden="true" />
      Pendientes
    </h2>
    {cargando ? (
      <p className="py-3 text-center text-sm text-gray-600">Cargando…</p>
    ) : falla ? (
      <div role="alert" className="py-3 text-center">
        <p className="text-sm font-bold text-error">No se pudo cargar</p>
        <BotonReintentar onClick={onReintentar} className="mt-2" />
      </div>
    ) : (
      <ul className="grid gap-2 sm:grid-cols-2">
        {pendientes.map(({ id, etiqueta, cantidad, icono: Icono, onAbrir }) => (
          <li key={id}>
            <button
              type="button"
              onClick={onAbrir}
              className="flex min-h-14 w-full items-center justify-between gap-3 rounded-xl border border-white/10 bg-white/[0.03] px-3 py-2.5 text-left transition-colors hover:border-red-600"
            >
              <span className="flex min-w-0 items-center gap-2">
                <Icono size={16} className="shrink-0 text-red-500" aria-hidden="true" />
                <span className="text-sm font-bold text-white">{etiqueta}</span>
              </span>
              <span className="flex shrink-0 items-center gap-1">
                {cantidad > 0 ? (
                  <span className="text-2xl font-black text-aviso">{cantidad}</span>
                ) : (
                  <span className="text-xs font-bold text-ok">Todo al día</span>
                )}
                <ChevronRight size={14} className="text-gray-500" aria-hidden="true" />
              </span>
            </button>
          </li>
        ))}
      </ul>
    )}
  </section>
);

const ListaAtencion = ({ titulo, detalle, cantidad, icono: Icono, elementos, vacio, accion, onAccion, extra, falla, cargando, onReintentar }) => (
  <section className="rounded-2xl border border-white/10 bg-[#090909] p-4 shadow-xl sm:p-5" aria-label={titulo}>
    <div className="mb-3 flex items-center justify-between gap-3">
      <div className="min-w-0">
        <h2 className="flex items-center gap-2 text-base font-bold text-white">
          <Icono size={16} className="shrink-0 text-red-500" aria-hidden="true" />
          <span>
            {titulo}
            {!cargando && !falla && Boolean(cantidad) && <span className="text-aviso"> {cantidad}</span>}
          </span>
        </h2>
        <p className="mt-1 text-xs text-gray-500">{detalle}</p>
      </div>
      <button
        type="button"
        onClick={onAccion}
        className="inline-flex min-h-11 shrink-0 items-center gap-1 rounded-lg border border-white/10 bg-white/[0.04] px-3 py-1.5 text-sm font-bold text-white transition-colors hover:border-red-600 hover:bg-red-600"
      >
        {accion} <ChevronRight size={12} />
      </button>
    </div>
    {cargando ? (
      <p className="py-6 text-center text-sm text-gray-600">Cargando…</p>
    ) : falla ? (
      <div role="alert" className="py-6 text-center">
        <p className="text-sm font-bold text-error">No se pudo cargar</p>
        <BotonReintentar onClick={onReintentar} className="mt-2" />
      </div>
    ) : elementos.length === 0 ? (
      <p className="py-6 text-center text-sm text-gray-500">{vacio}</p>
    ) : (
      <ul className="divide-y divide-white/5">
        {elementos.map((elemento) => (
          <li key={elemento.id} className="flex items-center justify-between gap-3 py-2.5">
            <span className="min-w-0">
              <span className="block truncate text-sm font-bold text-white">{elemento.principal}</span>
              {elemento.secundario && <span className="block truncate text-xs text-gray-500">{elemento.secundario}</span>}
            </span>
            <span className="shrink-0 text-xs font-black text-aviso">{elemento.valor}</span>
          </li>
        ))}
      </ul>
    )}
    {extra && <p className="mt-2 text-right text-xs text-gray-500">{extra}</p>}
  </section>
);

export default Inicio;
