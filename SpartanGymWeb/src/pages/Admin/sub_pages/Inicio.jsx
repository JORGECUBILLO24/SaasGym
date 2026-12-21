import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowDownRight,
  ArrowUpRight,
  Building2,
  Calendar,
  ChevronRight,
  ClipboardList,
  CreditCard,
  DollarSign,
  Landmark,
  Package,
  ShoppingBag,
  Sparkles,
  TrendingUp,
  UserCheck,
  Users,
} from 'lucide-react';

import { formatearMoneda, obtenerNombreGimnasio, useConfiguracionApp } from '../../../utils/configuracionApp';
import { existenciaDe, productosEnAlerta } from '../../../utils/alertaStock';
import { inventarioApi, membresiasApi, operacionApi, personalApi, reportesApi, sucursalesApi } from '../../../services/api';

// La API devuelve hasta 8 vencimientos de los próximos 15 días.
const MAXIMO_VENCIMIENTOS = 8;
const MAXIMO_STOCK_BAJO = 8;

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
  return dias === 1 ? 'Mañana' : `En ${dias} días`;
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
  tiposMembresia: 0,
  sucursales: 0,
  vencimientos: [],
  stockBajo: [],
  nombresSucursal: {},
};

const Inicio = () => {
  const navegar = useNavigate();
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
      membresiasApi.tipos(),
      sucursalesApi.listar(),
      reportesApi.inicio(),
    ]).then(([reporte, personal, inventario, recepcion, tipos, sucursales, inicioMes]) => {
      if (!vigente) return;
      const reporteDatos = reporte.status === 'fulfilled' ? reporte.value : {};
      const mesDatos = inicioMes.status === 'fulfilled' ? inicioMes.value : {};
      const personalDatos = personal.status === 'fulfilled' ? personal.value : [];
      const inventarioDatos = inventario.status === 'fulfilled' ? inventario.value : [];
      const recepcionDatos = recepcion.status === 'fulfilled' ? recepcion.value : {};
      const tiposDatos = tipos.status === 'fulfilled' ? tipos.value : [];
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
        tiposMembresia: tiposDatos.length,
        sucursales: sucursalesDatos.length,
        vencimientos: recepcionDatos.proximosVencimientos || [],
        stockBajo: productosEnAlerta(inventarioDatos),
        nombresSucursal: Object.fromEntries(sucursalesDatos.map((sucursal) => [sucursal.id, sucursal.nombre])),
      });
      setFallos({
        reporte: reporte.status !== 'fulfilled',
        // Los socios activos también salen del inicio de recepción: solo falla si fallaron los dos.
        sociosActivos: reporte.status !== 'fulfilled' && recepcion.status !== 'fulfilled',
        personal: personal.status !== 'fulfilled',
        inventario: inventario.status !== 'fulfilled',
        recepcion: recepcion.status !== 'fulfilled',
        tipos: tipos.status !== 'fulfilled',
        sucursales: sucursales.status !== 'fulfilled',
        inicioMes: inicioMes.status !== 'fulfilled',
      });
      setCargando(false);
    });
    return () => {
      vigente = false;
    };
  }, [intento]);

  const totalVencimientos = resumenAdmin.vencimientos.length;
  const indicadoresDinamicos = [
    {
      titulo: 'Socios activos',
      valor: resumenAdmin.sociosActivos,
      falla: fallos.sociosActivos,
      detalle: resumenAdmin.sociosRegistrados > 0
        ? `De ${resumenAdmin.sociosRegistrados} registrados`
        : 'Con membresía vigente',
      icono: Users,
      color: 'text-blue-500',
    },
    {
      titulo: 'Ingresos mes',
      valorMonto: resumenAdmin.ingresosMes,
      falla: fallos.inicioMes,
      // Sin ingresos no hay margen que calcular: "0%" se leería como un dato real.
      detalle: resumenAdmin.ingresosMes > 0 ? `${resumenAdmin.margenMes}% margen del mes` : '— margen del mes',
      icono: DollarSign,
      color: 'text-green-500',
    },
    {
      titulo: 'Por vencer',
      valor: totalVencimientos >= MAXIMO_VENCIMIENTOS ? `${totalVencimientos}+` : totalVencimientos,
      falla: fallos.recepcion,
      detalle: 'Próximos 15 días',
      icono: Calendar,
      color: 'text-red-500',
    },
    { titulo: 'Personal', valor: resumenAdmin.personalActivo, falla: fallos.personal, detalle: 'Cuentas activas', icono: UserCheck, color: 'text-orange-500' },
  ];

  // Datos que no repiten las tarjetas de abajo.
  const pulsoDinamico = [
    { etiqueta: 'Stock bajo', valor: String(resumenAdmin.stockBajo.length), falla: fallos.inventario, icono: Package },
    { etiqueta: 'Sucursales', valor: String(resumenAdmin.sucursales), falla: fallos.sucursales, icono: Building2 },
    { etiqueta: 'Planes', valor: String(resumenAdmin.tiposMembresia), falla: fallos.tipos, icono: CreditCard },
  ];

  return (
    <div className="inicio-admin workspace-page min-h-full w-full text-white">
      <section className="panel-operativo relative overflow-hidden rounded-2xl border border-white/10 bg-[#090909] p-5 shadow-2xl sm:p-6 lg:p-7">
        <div className="brillo-acento-operativo pointer-events-none absolute inset-y-0 right-0 hidden w-1/2 lg:block" />
        <div className="workspace-grid workspace-grid--split-wide relative z-10 items-center">
          <div className="max-w-3xl">
            <div className="inline-flex items-center gap-2 rounded-full border border-red-500/20 bg-red-500/10 px-3 py-1 text-[10px] font-black uppercase tracking-[0.22em] text-red-400">
              <Sparkles size={13} />
              Centro de mando
            </div>
            <h1 className="mt-4 text-2xl font-black leading-tight text-white sm:text-3xl lg:text-4xl">
              Operación {nombreGimnasio} en tiempo real
            </h1>
            <p className="mt-3 max-w-2xl text-sm leading-6 text-gray-400">
              Lo que necesita atención hoy: pagos y pedidos pendientes, membresías por vencer y productos por reponer.
            </p>
          </div>

          {/* 2×2: Stock bajo, Sucursales, Planes y Rendimiento; en pantallas angostas, una columna. */}
          <div className="inicio-pulso-grid">
            {pulsoDinamico.map((pulso) => (
              <PulsoOperativo key={pulso.etiqueta} {...pulso} cargando={cargando} onReintentar={reintentar} />
            ))}
            <TarjetaRendimiento
              {...resumenAdmin.rendimiento}
              falla={fallos.inicioMes}
              cargando={cargando}
              onReintentar={reintentar}
            />
          </div>
        </div>
      </section>

      <div className="grid [grid-template-columns:repeat(auto-fit,minmax(150px,1fr))] gap-3 sm:gap-4">
        {indicadoresDinamicos.map((indicador) => (
          <TarjetaIndicador
            key={indicador.titulo}
            {...indicador}
            cargando={cargando}
            onReintentar={reintentar}
            valor={indicador.valorMonto != null ? formatearMonto(indicador.valorMonto) : indicador.valor}
          />
        ))}
      </div>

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
            onAbrir: () => navegar('/admin/finanzas'),
          },
          {
            id: 'pedidos',
            etiqueta: 'Pedidos de la app por retirar',
            cantidad: resumenAdmin.pedidosPorRetirar,
            icono: ShoppingBag,
            onAbrir: () => navegar('/admin/ventas'),
          },
        ]}
      />

      <div className="grid gap-4 lg:grid-cols-2">
        <ListaAtencion
          titulo="Membresías por vencer"
          icono={Calendar}
          vacio="Ninguna membresía vence en los próximos 15 días."
          falla={fallos.recepcion}
          cargando={cargando}
          onReintentar={reintentar}
          accion="Ir a membresías"
          onAccion={() => navegar('/admin/membresias')}
          elementos={resumenAdmin.vencimientos.map((vencimiento) => ({
            id: vencimiento.id,
            principal: vencimiento.socio,
            secundario: vencimiento.tipoMembresia,
            valor: diasRestantes(vencimiento.fechaVencimiento),
          }))}
        />
        <ListaAtencion
          titulo="Productos por reponer"
          icono={Package}
          vacio="No hay productos con stock bajo."
          falla={fallos.inventario}
          cargando={cargando}
          onReintentar={reintentar}
          accion="Ir a inventario"
          onAccion={() => navegar('/admin/inventario')}
          elementos={resumenAdmin.stockBajo.slice(0, MAXIMO_STOCK_BAJO).map((producto) => ({
            id: producto.id,
            principal: producto.nombre,
            secundario: resumenAdmin.nombresSucursal[producto.sucursalId] || producto.sucursal?.nombre || producto.categoria || '',
            valor: `${existenciaDe(producto)} ${!producto.unidad || producto.unidad === 'unidad' ? 'unid.' : producto.unidad}`,
          }))}
          extra={resumenAdmin.stockBajo.length > MAXIMO_STOCK_BAJO
            ? `y ${resumenAdmin.stockBajo.length - MAXIMO_STOCK_BAJO} más`
            : ''}
        />
      </div>

      <footer className="mt-2 flex flex-col gap-2 border-t border-white/5 pt-4 text-[10px] text-gray-600 sm:flex-row sm:items-center sm:justify-between sm:text-xs">
        <p>© {new Date().getFullYear()} {nombreGimnasio}. Todos los derechos reservados.</p>
        <p>Version 1.0.0</p>
      </footer>
    </div>
  );
};

const BotonReintentar = ({ onClick, className = '' }) => (
  <button
    type="button"
    onClick={onClick}
    className={`rounded-md border border-white/15 bg-white/[0.05] px-2 py-0.5 text-[10px] font-black uppercase text-white transition-colors hover:border-red-600 hover:bg-red-600 ${className}`}
  >
    Reintentar
  </button>
);

const PulsoOperativo = ({ etiqueta, valor, falla, cargando, onReintentar, icono: Icono }) => (
  <article className="pulso-operativo rounded-2xl border border-white/10 bg-white/[0.03] p-3 text-center backdrop-blur-sm">
    <Icono className="mx-auto text-red-500" size={18} />
    {cargando ? (
      <p className="mt-2 text-lg font-black text-gray-600" aria-label="Cargando">…</p>
    ) : falla ? (
      <div role="alert" className="mt-2">
        <p className="text-[10px] font-bold leading-3 text-orange-400">No se pudo cargar</p>
        <BotonReintentar onClick={onReintentar} className="mt-1" />
      </div>
    ) : (
      <p className="mt-2 text-lg font-black text-white">{valor}</p>
    )}
    <p className="mt-0.5 truncate text-[9px] font-black uppercase tracking-widest text-gray-500">{etiqueta}</p>
  </article>
);

// Ingresos de lo que va del mes contra el mismo tramo del mes anterior, y renovación de 30 días.
// Mismo tamaño y formato que Stock bajo, Sucursales y Planes: el dato arriba, el detalle en chico.
const TarjetaRendimiento = ({
  variacion,
  inicioTramoAnterior,
  finTramoAnterior,
  tasaRenovacion,
  sociosConVencimiento,
  sociosRenovados,
  falla,
  cargando,
  onReintentar,
}) => {
  const sube = variacion != null && variacion > 0;
  const baja = variacion != null && variacion < 0;
  const Flecha = baja ? ArrowDownRight : ArrowUpRight;
  const tramo = textoTramo(inicioTramoAnterior, finTramoAnterior);
  return (
    <section
      aria-label="Rendimiento"
      className="pulso-operativo flex flex-col items-center rounded-2xl border border-white/10 bg-white/[0.03] p-3 text-center backdrop-blur-sm"
    >
      <TrendingUp className="text-red-500" size={18} aria-hidden="true" />
      {cargando ? (
        <p className="mt-2 text-lg font-black text-gray-600" aria-label="Cargando">…</p>
      ) : falla ? (
        <div role="alert" className="mt-2">
          <p className="text-[10px] font-bold leading-3 text-orange-400">No se pudo cargar</p>
          <BotonReintentar onClick={onReintentar} className="mt-1" />
        </div>
      ) : variacion == null ? (
        <p className="mt-2 text-xs font-black leading-tight text-gray-400">Sin datos del mes anterior</p>
      ) : (
        <p
          className={`mt-2 inline-flex items-center gap-0.5 text-lg font-black ${sube ? 'text-green-400' : baja ? 'text-red-400' : 'text-white'}`}
          aria-label={`Ingresos ${sube ? 'suben' : baja ? 'bajan' : 'sin cambio'} ${Math.abs(variacion)} %`}
          title={tramo ? `Ingresos ${tramo}` : undefined}
        >
          {(sube || baja) && <Flecha size={16} aria-hidden="true" />}
          {sube ? '+' : baja ? '−' : ''}{Math.abs(variacion)}%
        </p>
      )}
      <p className="mt-0.5 truncate text-[9px] font-black uppercase tracking-widest text-gray-500">Rendimiento</p>
      {!cargando && !falla && (
        <p className="mt-1 text-[9px] font-bold leading-3 text-gray-500">
          {tasaRenovacion == null
            ? 'Renovación 30 días: nadie venció'
            : `Renovación 30 días: ${tasaRenovacion}% (${sociosRenovados} de ${sociosConVencimiento})`}
        </p>
      )}
    </section>
  );
};

// Lo que espera a recepción. Con 0 dice "Todo al día" en vez de esconderse.
const BloquePendientes = ({ pendientes, falla, cargando, onReintentar }) => (
  <section className="rounded-2xl border border-white/10 bg-[#090909] p-4 shadow-xl sm:p-5" aria-label="Pendientes">
    <h2 className="mb-3 flex items-center gap-2 text-sm font-black uppercase tracking-wider text-white">
      <ClipboardList size={16} className="text-red-500" aria-hidden="true" />
      Pendientes
    </h2>
    {cargando ? (
      <p className="py-3 text-center text-sm text-gray-600">Cargando…</p>
    ) : falla ? (
      <div role="alert" className="py-3 text-center">
        <p className="text-sm font-bold text-orange-400">No se pudo cargar</p>
        <BotonReintentar onClick={onReintentar} className="mt-2" />
      </div>
    ) : (
      <ul className="grid gap-2 sm:grid-cols-2">
        {pendientes.map(({ id, etiqueta, cantidad, icono: Icono, onAbrir }) => (
          <li key={id}>
            <button
              type="button"
              onClick={onAbrir}
              className="flex min-h-12 w-full items-center justify-between gap-3 rounded-xl border border-white/10 bg-white/[0.03] px-3 py-2.5 text-left transition-colors hover:border-red-600"
            >
              <span className="flex min-w-0 items-center gap-2">
                <Icono size={16} className="shrink-0 text-red-500" aria-hidden="true" />
                <span className="truncate text-sm font-bold text-white">{etiqueta}</span>
              </span>
              <span className="flex shrink-0 items-center gap-1">
                {cantidad > 0 ? (
                  <span className="text-lg font-black text-orange-400">{cantidad}</span>
                ) : (
                  <span className="text-xs font-bold text-green-400">Todo al día</span>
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

const TarjetaIndicador = ({ titulo, valor, detalle, falla, cargando, onReintentar, icono: Icono, color }) => (
  <article className="tarjeta-indicador flex items-center justify-between rounded-xl border border-white/5 bg-[#090909] p-3 shadow-xl transition-all duration-300 hover:-translate-y-0.5 hover:border-white/10 sm:p-4">
    <div className="min-w-0 overflow-hidden">
      <p className="mb-1 truncate text-[9px] font-bold uppercase tracking-wider text-gray-500 sm:text-[10px]">{titulo}</p>
      {cargando ? (
        <h2 className="text-xl font-black leading-none text-gray-600 sm:text-2xl" aria-label="Cargando">…</h2>
      ) : falla ? (
        <div role="alert">
          <h2 className="text-sm font-black leading-tight text-orange-400">No se pudo cargar</h2>
          <BotonReintentar onClick={onReintentar} className="mt-2" />
        </div>
      ) : (
        <>
          <h2 className="text-xl font-black leading-none sm:text-2xl">{valor}</h2>
          <p className="mt-2 truncate text-[10px] font-bold text-gray-500">{detalle}</p>
        </>
      )}
    </div>
    <div className={`ml-2 shrink-0 rounded-lg bg-white/5 p-2 ${color}`}>
      <Icono size={18} className="sm:h-5 sm:w-5" />
    </div>
  </article>
);

const ListaAtencion = ({ titulo, icono: Icono, elementos, vacio, accion, onAccion, extra, falla, cargando, onReintentar }) => (
  <section className="rounded-2xl border border-white/10 bg-[#090909] p-4 shadow-xl sm:p-5" aria-label={titulo}>
    <div className="mb-3 flex items-center justify-between gap-3">
      <h2 className="flex items-center gap-2 text-sm font-black uppercase tracking-wider text-white">
        <Icono size={16} className="text-red-500" aria-hidden="true" />
        {titulo}
      </h2>
      <button
        type="button"
        onClick={onAccion}
        className="inline-flex items-center gap-1 rounded-lg border border-white/10 bg-white/[0.04] px-3 py-1.5 text-[10px] font-black uppercase text-white transition-colors hover:border-red-600 hover:bg-red-600"
      >
        {accion} <ChevronRight size={12} />
      </button>
    </div>
    {cargando ? (
      <p className="py-6 text-center text-sm text-gray-600">Cargando…</p>
    ) : falla ? (
      <div role="alert" className="py-6 text-center">
        <p className="text-sm font-bold text-orange-400">No se pudo cargar</p>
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
            <span className="shrink-0 text-xs font-black text-orange-400">{elemento.valor}</span>
          </li>
        ))}
      </ul>
    )}
    {extra && <p className="mt-2 text-right text-xs text-gray-500">{extra}</p>}
  </section>
);

export default Inicio;
