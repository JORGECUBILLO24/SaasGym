import { fechaDia, hoyLocal } from '../../utils/fechaLocal';
import { plazo } from '../../utils/suscripcion';

/** Hoy, el último día pagado y el cierre, en el orden en que caen. No está a escala. */
const LineaVigencia = ({ suscripcion }) => {
  const { proximoCobro, seSuspendeEl, suspendidoDesde, enPrueba, diasRestantes, estado } = suscripcion;
  if (!proximoCobro) return null;
  const vencio = diasRestantes < 0;
  const suspendido = estado === 'SUSPENDIDO_POR_PAGO';
  const hoy = { punto: 'hoy', fecha: hoyLocal(), nombre: 'Hoy' };
  const vence = {
    punto: 'vence',
    fecha: proximoCobro,
    nombre: enPrueba ? `La prueba ${vencio ? 'terminó' : 'termina'} ${plazo(diasRestantes)}` : `${vencio ? 'Venció' : 'Vence'} ${plazo(diasRestantes)}`,
  };
  const cierre = {
    punto: 'cierre',
    fecha: suspendidoDesde || seSuspendeEl,
    nombre: suspendido ? 'Se suspendió' : 'Se suspende si no paga',
  };
  const puntos = suspendido ? [vence, cierre, hoy] : vencio ? [vence, hoy, cierre] : [hoy, vence, cierre];
  const tramo = (indice) => (suspendido && indice === 1 ? 'cerrado' : !vencio && indice === 0 ? 'pagado' : 'margen');
  const lugarDeHoy = puntos.indexOf(hoy);

  return (
    <ol aria-label="Fechas de la suscripción" className="pf-linea">
      {puntos.map(({ punto, fecha, nombre }, indice) => (
        <li key={punto} data-punto={punto} data-tramo={tramo(indice)} data-pasado={indice < lugarDeHoy}>
          <strong>{fechaDia(fecha)}</strong>
          <span className="pf-nota">{nombre}</span>
        </li>
      ))}
    </ol>
  );
};

export default LineaVigencia;
