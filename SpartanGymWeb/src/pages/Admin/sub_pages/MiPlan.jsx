import { useCallback, useState } from 'react';
import { Check, X } from 'lucide-react';
import UsoPlan from '../../../components/UsoPlan';
import { ErrorCarga } from '../../../components/pantalla/Estados';
import { Encabezado, Pantalla } from '../../../components/pantalla/Pantalla';
import { suscripcionApi } from '../../../services/api';
import { fechaDia } from '../../../utils/fechaLocal';
import { NOMBRE_PRODUCTO, mediosDeContacto } from '../../../utils/marcaProducto';
import { MODULOS } from '../../../utils/modulosPlan';
import { plazo } from '../../../utils/suscripcion';
import { useCarga } from '../../../utils/useCarga';
import { useProducto } from '../../../utils/useProducto';
import './miPlan.css';

const vigencia = ({ enPrueba, venceEl, diasRestantes }) => {
  if (!venceEl) return 'No tiene fecha de vencimiento.';
  const verbo = diasRestantes < 0 ? (enPrueba ? 'terminó' : 'venció') : (enPrueba ? 'termina' : 'vence');
  return `${enPrueba ? 'Tu periodo de prueba' : 'Tu suscripción'} ${verbo} el ${fechaDia(venceEl)}, ${plazo(diasRestantes)}.`;
};

/** Lo que el dueño tiene contratado, cuánto lleva usado y hasta cuándo. */
const MiPlan = () => {
  const [datos, setDatos] = useState(null);
  const cargar = useCallback(async () => setDatos(await suscripcionApi.plan()), []);
  const carga = useCarga(cargar);
  const { contacto, politicaReembolso } = useProducto();

  if (carga.estado === 'error') {
    return <Pantalla><div className="pantalla-panel"><ErrorCarga titulo="No se pudo cargar tu plan" detalle={carga.detalle} onReintentar={carga.reintentar} /></div></Pantalla>;
  }
  if (!datos) return <Pantalla><p role="status">Cargando tu plan…</p></Pantalla>;

  const { plan } = datos;
  const medios = mediosDeContacto(contacto, 'cambiar mi plan');
  return (
    <Pantalla>
      <Encabezado titulo={plan.nombre || 'Sin límites'} detalle={vigencia(datos)} />
      <div className="mi-plan">
        <section aria-labelledby="mi-plan-uso" className="pantalla-panel">
          <h3 id="mi-plan-uso">Lo que usas</h3>
          <UsoPlan plan={plan} />
          <p className="pantalla-nota">El personal cuenta las cuentas activas, con los administradores. Un socio cuenta mientras su membresía esté vigente.</p>
        </section>
        <section aria-labelledby="mi-plan-partes" className="pantalla-panel">
          <h3 id="mi-plan-partes">Lo que incluye</h3>
          <ul>
            {MODULOS.map(({ valor, nombre, detalle }) => {
              const incluido = plan.modulos.includes(valor);
              const Icono = incluido ? Check : X;
              return (
                <li key={valor} data-incluido={incluido}>
                  <Icono size={18} aria-hidden="true" />
                  <div><strong>{nombre}</strong>{!incluido && <span> (no incluido)</span>}<p className="pantalla-nota">{detalle}</p></div>
                </li>
              );
            })}
          </ul>
          <p className="pantalla-nota">Socios, membresías, entrada con QR, personal, sucursales y mensajes van en todos los planes.</p>
        </section>
      </div>
      <p className="pantalla-nota mi-plan-contacto">
        Para ampliar tu plan o cambiarlo, habla con el soporte de {NOMBRE_PRODUCTO}{medios.length ? ': ' : '.'}
        {medios.map(({ tipo, texto, demo }, i) => <span key={tipo}>{i > 0 && ' o '}<a href={demo}>{tipo} {texto}</a></span>)}{medios.length > 0 && '.'}
        {politicaReembolso && <> Lee la <a href="/reembolsos" target="_blank" rel="noreferrer">política de reembolso</a>.</>}
      </p>
    </Pantalla>
  );
};

export default MiPlan;
