import { useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  ArrowDownLeft,
  ArrowUpRight,
  CheckCircle2,
  CreditCard,
  RefreshCw,
  Save,
  Wallet,
} from 'lucide-react';
import {
  formatearMoneda,
  MONEDAS_DISPONIBLES,
  useConfiguracionApp,
} from '../../../utils/configuracionApp';
import { finanzasApi } from '../../../services/api';
import { usePermisos } from '../../../context/ModulosContext';
import { resumirFinanzas, tipoDeMovimiento } from '../../../utils/finanzas';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import CuentasBancarias from '../../../components/CuentasBancarias';
import { plural } from '../../../utils/textos';
import { useEnvios } from '../../../utils/envios';
import { useALaVista } from '../../../utils/useALaVista';

const categoriasFinancieras = ['Membresía', 'Suplemento', 'Servicios', 'Mantenimiento'];
// Las membresías se cobran en Renovaciones y ya entran al balance: anotarlas aquí las contaría dos veces.
const categoriasDelFormulario = categoriasFinancieras.filter((categoria) => categoria !== 'Membresía');
const movimientoInicial = {
  concepto: '', monto: '', tipo: 'ingreso', metodo: 'Efectivo', categoria: 'Suplemento',
};

const Finanzas = () => {
  const configuracion = useConfiguracionApp();
  const monedaActual = MONEDAS_DISPONIBLES.find((moneda) => moneda.codigo === configuracion.currency) || MONEDAS_DISPONIBLES[1];
  const formatearMonto = (valor) => formatearMoneda(valor, configuracion.currency);
  const [nuevoMovimiento, setNuevoMovimiento] = useState(movimientoInicial);
  const enviar = useEnvios('finanzas');
  const [transacciones, setTransacciones] = useState([]);
  const [filtro, setFiltro] = useState('todos');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isSaved, setIsSaved] = useState(false);
  const [actualizando, setActualizando] = useState(false);
  const [errorApi, setErrorApi] = useState('');
  const [avisoRepetido, setAvisoRepetido] = useState('');
  const [avisos, setAvisos] = useState(null);
  const [porAnular, setPorAnular] = useState(null);
  const puedeAnular = usePermisos().puede('ANULAR');
  const refAviso = useALaVista(errorApi || avisoRepetido);

  const { ingresos, egresos, balance, ingresosCount, porCategoria } = useMemo(
    () => resumirFinanzas(transacciones, categoriasFinancieras),
    [transacciones],
  );

  const cargarTransacciones = async () => {
    const [lista, dudas] = await Promise.all([finanzasApi.listar(), finanzasApi.avisos().catch(() => null)]);
    setTransacciones(lista);
    setAvisos(dudas);
  };

  useEffect(() => {
    Promise.resolve()
      .then(cargarTransacciones)
      .catch(() => setErrorApi('No se pudieron cargar los movimientos. Intenta actualizar.'));
  }, []);

  const actualizarDatos = async () => {
    setActualizando(true);
    setErrorApi('');
    try {
      await cargarTransacciones();
    } catch {
      setErrorApi('No se pudieron actualizar los movimientos.');
    }
    setActualizando(false);
  };

  const anular = async (motivo) => {
    await enviar(`anular-${porAnular.id}`, (clave) => finanzasApi.anular(porAnular.id, motivo, clave));
    setPorAnular(null);
    setAvisoRepetido(`«${porAnular.concepto}» quedó anulado y ya no suma.`);
    await cargarTransacciones().catch(() => setErrorApi('El movimiento se anuló, pero la lista no se pudo actualizar.'));
  };

  const transaccionesFiltradas = transacciones.filter((transaccion) =>
    filtro === 'todos' || tipoDeMovimiento(transaccion) === filtro
  );

  const handleMovimientoChange = (evento) => {
    const { name, value } = evento.target;
    setNuevoMovimiento((actual) => ({ ...actual, [name]: value }));
  };

  const guardarMovimiento = async (evento) => {
    evento.preventDefault();
    setIsSubmitting(true);
    setIsSaved(false);
    setErrorApi('');
    setAvisoRepetido('');
    try {
      const guardado = await enviar('movimiento', (clave) => finanzasApi.crear({
        tipo: nuevoMovimiento.tipo,
        concepto: nuevoMovimiento.concepto.trim(),
        monto: Number(nuevoMovimiento.monto),
        metodo: nuevoMovimiento.metodo,
        categoria: nuevoMovimiento.categoria,
      }, clave));
      if (guardado?.repetido) {
        setAvisoRepetido('Ese movimiento ya estaba guardado: no se anotó otro. Si es uno nuevo, guárdalo de nuevo.');
      }
      setNuevoMovimiento(movimientoInicial);
      setIsSaved(true);
      window.setTimeout(() => setIsSaved(false), 1800);
      // Ya se guardó: si la lista no carga, no puede parecer que falló, o se anotaría dos veces.
      await cargarTransacciones()
        .catch(() => setErrorApi('El movimiento se guardó, pero la lista no se pudo actualizar.'));
    } catch (error) {
      setErrorApi(error?.message || 'No se pudo guardar el movimiento. Revisa los datos e inténtalo de nuevo.');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="workspace-page workspace-finance-page pb-4 text-white">
      <header className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold sm:text-2xl">Finanzas</h2>
          <p className="mt-1 text-sm text-gray-400">Balance, operaciones e historial de caja.</p>
        </div>
        <button
          type="button"
          onClick={actualizarDatos}
          disabled={actualizando}
          className="inline-flex min-h-11 items-center gap-2 rounded-xl px-3 text-sm font-semibold text-gray-300 transition-colors hover:bg-white/[0.06] hover:text-white disabled:opacity-60"
        >
          <RefreshCw size={15} className={actualizando ? 'animate-spin' : ''} />
          Actualizar
        </button>
      </header>

      <section className="finance-summary" aria-label="Resumen financiero">
        <div className="finance-summary-item finance-summary-balance">
          <span>Balance neto</span>
          <strong>{formatearMonto(balance)}</strong>
          <small>Ingresos menos egresos</small>
        </div>
        <div className="finance-summary-item">
          <span>Ingresos</span>
          <strong className="text-emerald-300">{formatearMonto(ingresos)}</strong>
          <small>{ingresosCount} {ingresosCount === 1 ? 'registro' : 'registros'}</small>
        </div>
        <div className="finance-summary-item">
          <span>Egresos</span>
          <strong className="text-white">{formatearMonto(egresos)}</strong>
          <small>Gastos registrados</small>
        </div>
        <div className="finance-summary-item">
          <span>Movimientos</span>
          <strong>{transacciones.length}</strong>
          <small>Registros de caja</small>
        </div>
      </section>

      {(errorApi || avisoRepetido) && (
        <div ref={refAviso} className="scroll-mt-20">
          {errorApi && <Aviso tipo="error" texto={errorApi} />}
          {avisoRepetido && <Aviso tipo="exito" texto={avisoRepetido} />}
        </div>
      )}

      <Dudas avisos={avisos} onAnular={puedeAnular ? setPorAnular : null} formatearMonto={formatearMonto} />

      <section className="finance-categories" aria-labelledby="finance-category-title">
        <h2 id="finance-category-title">Balance por categoría</h2>
        <dl className="finance-category-grid">
          {porCategoria.map((item) => (
            <div key={item.categoria} className="finance-category-item">
              <dt>{item.categoria}</dt>
              <dd className={item.balance > 0 ? 'text-ok' : item.balance < 0 ? 'text-error' : 'text-gray-200'}>
                {formatearMonto(item.balance)}
              </dd>
              <dd><small>{item.movimientos} {item.movimientos === 1 ? 'movimiento' : 'movimientos'}</small></dd>
            </div>
          ))}
        </dl>
      </section>

      <div className="workspace-grid finance-workspace">
        <section className="finance-operations" aria-labelledby="finance-operations-title">
          <div className="finance-panel-heading">
            <div className="flex items-center gap-2.5">
              <Wallet size={17} className="text-red-400" />
              <h2 id="finance-operations-title">Registrar movimiento</h2>
            </div>
          </div>

          <form onSubmit={guardarMovimiento} className="finance-operation-form">
            <div className="finance-kind-toggle" role="group" aria-label="Tipo de movimiento">
              <button
                type="button"
                onClick={() => setNuevoMovimiento((actual) => ({ ...actual, tipo: 'ingreso' }))}
                aria-pressed={nuevoMovimiento.tipo === 'ingreso'}
                className={nuevoMovimiento.tipo === 'ingreso' ? 'is-income' : ''}
              >
                <ArrowDownLeft size={15} /> Ingreso
              </button>
              <button
                type="button"
                onClick={() => setNuevoMovimiento((actual) => ({ ...actual, tipo: 'gasto' }))}
                aria-pressed={nuevoMovimiento.tipo === 'gasto'}
                className={nuevoMovimiento.tipo === 'gasto' ? 'is-expense' : ''}
              >
                <ArrowUpRight size={15} /> Gasto
              </button>
            </div>

            <label className="finance-field-wrap">
              <span>Concepto</span>
              <input
                type="text"
                name="concepto"
                required
                maxLength={120}
                value={nuevoMovimiento.concepto}
                onChange={handleMovimientoChange}
                placeholder="Ej. Pago de luz"
                className="finance-field"
              />
            </label>

            <div className="finance-field-row">
              <label className="finance-field-wrap">
                <span>Monto · {monedaActual.simbolo}</span>
                <input
                  type="number"
                  name="monto"
                  min="0.01"
                  step="0.01"
                  required
                  value={nuevoMovimiento.monto}
                  onChange={handleMovimientoChange}
                  placeholder="0.00"
                  className="finance-field"
                />
              </label>
              <label className="finance-field-wrap">
                <span>Categoría</span>
                <select name="categoria" value={nuevoMovimiento.categoria} onChange={handleMovimientoChange} className="finance-field">
                  {categoriasDelFormulario.map((categoria) => <option key={categoria} value={categoria}>{categoria}</option>)}
                </select>
              </label>
            </div>

            <fieldset className="finance-payment-fieldset">
              <legend>Método de pago</legend>
              <div className="finance-payment-options">
                {['Efectivo', 'Tarjeta', 'Transferencia'].map((metodo) => (
                  <button
                    key={metodo}
                    type="button"
                    onClick={() => setNuevoMovimiento((actual) => ({ ...actual, metodo }))}
                    aria-pressed={nuevoMovimiento.metodo === metodo}
                    className={nuevoMovimiento.metodo === metodo ? 'is-selected' : ''}
                  >
                    {metodo === 'Transferencia' ? 'Transfer.' : metodo}
                  </button>
                ))}
              </div>
            </fieldset>

            <label className="finance-field-wrap">
              <span>Promoción</span>
              <select disabled value="" className="finance-field text-gray-500">
                <option value="">Sin promociones disponibles</option>
              </select>
            </label>

            <button type="submit" disabled={isSubmitting} className="finance-submit-button">
              {isSaved ? <CheckCircle2 size={16} /> : isSubmitting ? <RefreshCw size={15} className="animate-spin" /> : <Save size={16} />}
              {isSubmitting ? 'Guardando…' : isSaved ? 'Movimiento guardado' : 'Guardar movimiento'}
            </button>
          </form>
        </section>

        <section className="finance-history" aria-labelledby="finance-history-title">
          <div className="finance-panel-heading finance-history-heading">
            <div>
              <h2 id="finance-history-title">Movimientos</h2>
              <p>{transaccionesFiltradas.length} {transaccionesFiltradas.length === 1 ? 'registro' : 'registros'}</p>
            </div>
            <div className="finance-history-filters" role="group" aria-label="Filtrar movimientos">
              {[
                ['todos', 'Todos'],
                ['ingreso', 'Ingresos'],
                ['gasto', 'Gastos'],
              ].map(([valor, etiqueta]) => (
                <button
                  key={valor}
                  type="button"
                  onClick={() => setFiltro(valor)}
                  aria-pressed={filtro === valor}
                >
                  {etiqueta}
                </button>
              ))}
            </div>
          </div>

          <ul className="finance-transaction-list">
            {transaccionesFiltradas.map((transaccion) => (
              <li key={transaccion.id} className="finance-transaction-row">
                <div className="finance-transaction-description">
                  <span className={`finance-transaction-icon ${tipoDeMovimiento(transaccion) === 'ingreso' ? 'is-income' : 'is-expense'}`} aria-hidden="true">
                    {tipoDeMovimiento(transaccion) === 'ingreso' ? <ArrowDownLeft size={15} /> : <ArrowUpRight size={15} />}
                  </span>
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-white">{transaccion.concepto || 'Movimiento'}</p>
                    <p className="finance-transaction-meta">
                      {[transaccion.categoria, transaccion.metodo, formatearFecha(transaccion.fechaTransaccion)]
                        .filter(Boolean)
                        .join(' · ')}
                    </p>
                  </div>
                </div>
                <strong className={`finance-transaction-amount ${tipoDeMovimiento(transaccion) === 'ingreso' ? 'is-income' : 'is-expense'}`}>
                  {tipoDeMovimiento(transaccion) === 'ingreso' ? '+' : '−'} {formatearMonto(transaccion.monto)}
                </strong>
                {puedeAnular && transaccion.origen === 'MANUAL' && (
                  <button type="button" className="finance-void" aria-label={`Anular ${transaccion.concepto}`} onClick={() => setPorAnular(transaccion)}>Anular</button>
                )}
              </li>
            ))}
            {!transaccionesFiltradas.length && (
              <li className="finance-empty-state">
                <CreditCard size={18} />
                <p>{transacciones.length ? 'No hay movimientos para este filtro.' : 'Aún no hay movimientos registrados.'}</p>
              </li>
            )}
          </ul>
        </section>
      </div>

      {porAnular && (
        <DialogoConfirmar
          titulo="Anular este movimiento"
          mensaje={`«${porAnular.concepto}», ${formatearMonto(porAnular.monto)}. Deja de sumar en Finanzas y Reportes. Queda registrado y no se puede deshacer.`}
          textoConfirmar="Anular movimiento"
          campo={{ etiqueta: 'Motivo', minLength: 3, maxLength: 255 }}
          onConfirmar={anular}
          onCancelar={() => setPorAnular(null)}
        />
      )}

      <CuentasBancarias />
    </div>
  );
};

/** Lo que puede estar mal contado. No se corrige solo: el gimnasio decide si esas membresías ya se cobraron. */
const Dudas = ({ avisos, onAnular, formatearMonto }) => {
  const aMano = avisos?.membresiasAMano ?? [];
  if (!aMano.length && !avisos?.sinSucursal) return null;
  return (
    <section className="finance-warning" aria-label="Para revisar">
      {avisos.sinSucursal > 0 && (
        <p><strong>{plural(avisos.sinSucursal, 'movimiento sin sucursal', 'movimientos sin sucursal')}.</strong> Solo se ven al elegir «Todas las sucursales».</p>
      )}
      {aMano.length > 0 && (
        <details>
          <summary><strong>{plural(aMano.length, 'membresía anotada a mano', 'membresías anotadas a mano')}.</strong> Si también se cobró en Renovaciones, cuenta dos veces: anula la que sobre.</summary>
          <ul className="finance-transaction-list">
            {aMano.map((movimiento) => (
              <li key={movimiento.id} className="finance-transaction-row">
                <span className="min-w-0">{movimiento.concepto} · {formatearFecha(movimiento.fechaTransaccion)} · {formatearMonto(movimiento.monto)}</span>
                {onAnular && <button type="button" className="finance-void" aria-label={`Anular la membresía anotada: ${movimiento.concepto}`} onClick={() => onAnular(movimiento)}>Anular</button>}
              </li>
            ))}
          </ul>
        </details>
      )}
    </section>
  );
};

const Aviso = ({ tipo, texto }) => (
  <div role={tipo === 'error' ? 'alert' : 'status'} className={`finance-notice ${tipo === 'exito' ? 'is-success' : 'is-error'}`}>
    {tipo === 'exito' ? <CheckCircle2 size={15} /> : <AlertCircle size={15} />}
    <span>{texto}</span>
  </div>
);

const formatearFecha = (valor) => {
  if (!valor) return '';
  const fecha = new Date(valor);
  if (Number.isNaN(fecha.getTime())) return '';
  return new Intl.DateTimeFormat('es-NI', { dateStyle: 'short', timeStyle: 'short' }).format(fecha);
};

export default Finanzas;
