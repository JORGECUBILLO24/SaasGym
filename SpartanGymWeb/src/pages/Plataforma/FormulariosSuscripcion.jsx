import { useState } from 'react';
import { Trash2 } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { formatearMoneda } from '../../utils/configuracionApp';
import { fechaDia, hoyLocal } from '../../utils/fechaLocal';
import Dialogo from './Dialogo';

// Cada formulario recibe { gimnasio, onHecho(mensaje), onCerrar }. onHecho lo cierra y recarga la página.

const NOMBRE_MONEDA = { NIO: 'córdobas', USD: 'dólares' };
const centavos = (monto) => Math.round(Number(monto || 0) * 100) / 100;
const opcional = (texto) => texto.trim() || undefined;
/** Una por formulario abierto: reintentar no suma dos veces. */
const useClave = () => useState(() => crypto.randomUUID())[0];

const Campo = ({ etiqueta, children }) => <label className="pf-campo"><span>{etiqueta}</span>{children}</label>;
const Entrada = ({ onValor, ...props }) => <input {...props} onChange={(evento) => onValor(evento.target.value)} className="pf-entrada" />;
const Nota = (props) => <Campo etiqueta="Nota (opcional)"><Entrada maxLength={300} {...props} /></Campo>;

export const RegistrarPago = ({ gimnasio, onHecho, onCerrar }) => {
  const { total, monedaCobro, estado } = gimnasio.suscripcion;
  const clave = useClave();
  const hoy = hoyLocal();
  const [fecha, setFecha] = useState(hoy);
  const [meses, setMeses] = useState('1');
  const [montoEscrito, setMontoEscrito] = useState(null);
  const [metodo, setMetodo] = useState('Transferencia');
  const [nota, setNota] = useState('');
  // Mientras no se escriba otro, el monto es el precio por los meses.
  const monto = montoEscrito ?? (total > 0 ? String(centavos(total * Number(meses))) : '');

  const enviar = async () => {
    await plataformaApi.registrarPago(gimnasio.id, { clave, fecha, monto: Number(monto), metodo, meses: Number(meses), nota: opcional(nota) });
    onHecho('Pago registrado.');
  };

  return (
    <Dialogo titulo={`Registrar pago de ${gimnasio.nombre}`} textoEnviar="Registrar" textoEnviando="Registrando…" onEnviar={enviar} onCerrar={onCerrar}>
      <div className="pf-dos">
        <Campo etiqueta="Fecha del pago"><Entrada type="date" required max={hoy} value={fecha} onValor={setFecha} /></Campo>
        <Campo etiqueta="Meses que cubre"><Entrada type="number" required min={1} max={24} step={1} value={meses} onValor={setMeses} data-foco-inicial /></Campo>
        <Campo etiqueta={`Monto en ${NOMBRE_MONEDA[monedaCobro]}`}>
          <Entrada type="number" inputMode="decimal" required min={0.01} step={0.01} value={monto} onValor={setMontoEscrito} />
        </Campo>
        <Campo etiqueta="Método">
          <select value={metodo} onChange={(evento) => setMetodo(evento.target.value)} className="pf-entrada">
            {['Transferencia', 'Efectivo', 'Tarjeta', 'Otro'].map((nombre) => <option key={nombre}>{nombre}</option>)}
          </select>
        </Campo>
      </div>
      <Nota value={nota} onValor={setNota} />
      <p className="pf-nota">{explicarPago(estado)}</p>
    </Dialogo>
  );
};

const explicarPago = (estado) => {
  if (estado === 'SIN_COBRO') return 'A este gimnasio no se le cobra. Con este pago empieza a cobrársele, y los meses cuentan desde hoy.';
  if (estado === 'SUSPENDIDO_POR_PAGO') return 'Los meses cuentan desde hoy, y se quita la suspensión por falta de pago.';
  return 'Los meses se suman al vencimiento que ya tiene.';
};

export const DarDias = ({ gimnasio, onHecho, onCerrar }) => {
  const clave = useClave();
  const [dias, setDias] = useState('');
  const [nota, setNota] = useState('');
  const { estado, proximoCobro } = gimnasio.suscripcion;

  const enviar = async () => {
    await plataformaApi.darDias(gimnasio.id, { clave, dias: Number(dias), nota: opcional(nota) });
    onHecho(`Días agregados: ${dias}.`);
  };

  return (
    <Dialogo titulo={`Dar días a ${gimnasio.nombre}`} textoEnviar="Dar días" onEnviar={enviar} onCerrar={onCerrar}>
      <Campo etiqueta="Días"><Entrada type="number" required min={1} max={365} step={1} value={dias} onValor={setDias} data-foco-inicial /></Campo>
      <Nota value={nota} onValor={setNota} />
      <p className="pf-nota">
        {estado === 'SUSPENDIDO_POR_PAGO'
          ? 'Cuentan desde hoy, y se quita la suspensión por falta de pago.'
          : `Se suman al vencimiento del ${fechaDia(proximoCobro)}. No se registra ningún pago.`}
      </p>
    </Dialogo>
  );
};

export const CambiarPrecio = ({ gimnasio, onHecho, onCerrar }) => {
  const { precioBase, monedaCobro, extras: actuales } = gimnasio.suscripcion;
  const [base, setBase] = useState(String(precioBase ?? ''));
  const [moneda, setMoneda] = useState(monedaCobro);
  const [extras, setExtras] = useState(() => actuales.map(({ nombre, monto }) => ({ clave: crypto.randomUUID(), nombre, monto: String(monto) })));
  const total = centavos(extras.reduce((suma, { monto }) => suma + centavos(monto), centavos(base)));

  const poner = (clave, cambio) => setExtras((lista) => lista.map((extra) => (extra.clave === clave ? { ...extra, ...cambio } : extra)));
  const enviar = async () => {
    await plataformaApi.cambiarPrecio(gimnasio.id, {
      precioBase: Number(base), monedaCobro: moneda, extras: extras.map(({ nombre, monto }) => ({ nombre: nombre.trim(), monto: Number(monto) })),
    });
    onHecho('Precio guardado.');
  };

  return (
    <Dialogo titulo={`Precio de ${gimnasio.nombre}`} textoEnviar="Guardar precio" onEnviar={enviar} onCerrar={onCerrar}>
      <div className="pf-dos">
        <Campo etiqueta="Precio base al mes">
          <Entrada type="number" inputMode="decimal" required min={0} step={0.01} value={base} onValor={setBase} data-foco-inicial />
        </Campo>
        <Campo etiqueta="Moneda de cobro">
          <select value={moneda} onChange={(evento) => setMoneda(evento.target.value)} className="pf-entrada">
            <option value="NIO">Córdobas (C$)</option>
            <option value="USD">Dólares (US$)</option>
          </select>
        </Campo>
      </div>
      {extras.map(({ clave, nombre, monto }, indice) => (
        <div key={clave} className="pf-extra">
          <Campo etiqueta={`Nombre del extra ${indice + 1}`}><Entrada required maxLength={80} value={nombre} onValor={(valor) => poner(clave, { nombre: valor })} /></Campo>
          <Campo etiqueta={`Monto del extra ${indice + 1}`}>
            <Entrada type="number" inputMode="decimal" required min={0} step={0.01} value={monto} onValor={(valor) => poner(clave, { monto: valor })} />
          </Campo>
          <button type="button" aria-label={`Quitar el extra ${indice + 1}`} onClick={() => setExtras((lista) => lista.filter((extra) => extra.clave !== clave))} className="pf-boton">
            <Trash2 size={16} aria-hidden="true" />
          </button>
        </div>
      ))}
      {extras.length < 20 && (
        <div>
          <button type="button" onClick={() => setExtras((lista) => [...lista, { clave: crypto.randomUUID(), nombre: '', monto: '' }])} className="pf-boton pf-boton-chico">
            Agregar extra
          </button>
        </div>
      )}
      <p aria-live="polite">Total al mes: <strong className="pf-cifra">{formatearMoneda(total, moneda)}</strong></p>
      <p className="pf-nota">Los extras solo suman al precio: no activan ni apagan funciones. Los pagos ya registrados no cambian.</p>
    </Dialogo>
  );
};

const MODALIDADES = [
  ['COBRO', 'Con cobro', 'Paga cada mes. Al vencer tiene 3 días de margen; al cuarto se suspende.'],
  ['PRUEBA', 'En prueba', 'No paga hasta la fecha que elijas.'],
  ['SIN_COBRO', 'Sin cobro', 'No vence ni se suspende por falta de pago.'],
];

export const CambiarVigencia = ({ gimnasio, onHecho, onCerrar }) => {
  const { modalidad: actual, proximoCobro } = gimnasio.suscripcion;
  const [modalidad, setModalidad] = useState(actual);
  const [venceEl, setVenceEl] = useState(proximoCobro || '');

  const enviar = async (confirmado) => {
    await plataformaApi.cambiarVigencia(gimnasio.id, {
      modalidad, ...(modalidad !== 'SIN_COBRO' && { venceEl }), ...(confirmado && { confirmarSuspension: true }),
    });
    onHecho('Cobro actualizado.');
  };

  return (
    <Dialogo titulo={`Cobro de ${gimnasio.nombre}`} textoEnviar="Guardar" onEnviar={enviar} onCerrar={onCerrar}>
      <fieldset>
        <legend className="sr-only">Cómo se le cobra</legend>
        {MODALIDADES.map(([valor, etiqueta, ayuda]) => (
          <label key={valor} className="pf-opcion">
            <input type="radio" name="modalidad" value={valor} checked={modalidad === valor} onChange={() => setModalidad(valor)} data-foco-inicial={modalidad === valor || undefined} />
            <span><strong>{etiqueta}</strong><span className="pf-nota block">{ayuda}</span></span>
          </label>
        ))}
      </fieldset>
      {modalidad !== 'SIN_COBRO' && (
        <Campo etiqueta="Vence el"><Entrada type="date" required value={venceEl} onValor={setVenceEl} /></Campo>
      )}
      <p className="pf-nota">
        {modalidad === 'SIN_COBRO' ? 'El precio se conserva por si vuelves a cobrarle.' : 'Es el último día con servicio pagado. No se registra ningún pago.'}
      </p>
    </Dialogo>
  );
};

export const AnularPago = ({ gimnasio, pago, onHecho, onCerrar }) => {
  const [motivo, setMotivo] = useState('');
  const enviar = async (confirmado) => {
    await plataformaApi.anularPago(gimnasio.id, pago.id, { motivo: motivo.trim(), ...(confirmado && { confirmarSuspension: true }) });
    onHecho('Pago anulado.');
  };
  return (
    <Dialogo titulo="¿Anular este pago?" textoEnviar="Anular pago" textoEnviando="Anulando…" peligro onEnviar={enviar} onCerrar={onCerrar}>
      <p>
        {formatearMoneda(pago.monto, pago.moneda)} del {fechaDia(pago.fecha)}. Se le quita a {gimnasio.nombre} el tiempo que cubría.
        El pago queda en la lista, marcado como anulado.
      </p>
      <Campo etiqueta="Motivo"><Entrada required maxLength={300} pattern=".*\S.*" title="Escribe por qué se anula." value={motivo} onValor={setMotivo} data-foco-inicial /></Campo>
    </Dialogo>
  );
};
