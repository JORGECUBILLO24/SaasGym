import { useEffect, useRef } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Check, Minus } from 'lucide-react';
import { formatearMoneda } from '../../utils/configuracionApp';
import { cuantoDescuenta, primerosMeses } from '../../utils/descuentos';
import { fechaDia } from '../../utils/fechaLocal';
import { mediosDeContacto } from '../../utils/marcaProducto';
import { CUPOS, MODULOS } from '../../utils/modulosPlan';

const numero = new Intl.NumberFormat('en-US');

const Precio = ({ plan: { precio, moneda, promocion } }) => {
  if (!promocion) return <p className="pg-precio"><strong>{formatearMoneda(precio, moneda)}</strong> al mes</p>;
  const { nombre, meses, terminaEl } = promocion;
  return (
    <div>
      <p className="pg-precio">
        <s><span className="sr-only">Antes </span>{formatearMoneda(precio, moneda)}</s>
        <strong>{formatearMoneda(promocion.precio, moneda)}</strong> al mes
      </p>
      <p className="pg-promocion">
        <strong>{nombre}:</strong> {cuantoDescuenta(promocion, moneda)} menos {primerosMeses(meses) || 'cada mes'}.
        {meses && ` Después, ${formatearMoneda(precio, moneda)} al mes.`}
        {terminaEl && ` Si contratas hasta el ${fechaDia(terminaEl)}.`}
      </p>
    </div>
  );
};

/** Los planes en una sola hoja, con los renglones a la misma altura para poder compararlos. */
const PlanesProducto = ({ planes, contacto, politica }) => {
  const seccion = useRef(null);
  const { hash } = useLocation();
  const [especial] = mediosDeContacto(contacto, 'un plan a la medida');

  // Llegan después que la página: quien entró por /#planes todavía no ha bajado.
  useEffect(() => { if (hash === '#planes') seccion.current?.scrollIntoView(); }, [hash]);

  return (
    <section ref={seccion} id="planes" className="pg-ancho pg-planes" aria-labelledby="pg-planes">
      <h2 id="pg-planes">Planes.</h2>
      <p className="pg-planes-todos">Todos traen socios, membresías, entrada con QR, personal, sucursales y mensajes.</p>
      <div className="pg-hoja">
        {planes.map((plan) => {
          const [medio] = mediosDeContacto(contacto, `el plan ${plan.nombre}`);
          return (
            <article key={plan.id} aria-labelledby={`plan-${plan.id}`}>
              <h3 id={`plan-${plan.id}`}>{plan.nombre}</h3>
              <p className="pg-plan-para">{plan.descripcion}</p>
              <Precio plan={plan} />
              <dl>
                {CUPOS.map(({ campo, nombre, enElPlan }) => (
                  <div key={campo}><dt>{nombre}</dt><dd>{plan[enElPlan] === null ? 'Sin límite' : numero.format(plan[enElPlan])}</dd></div>
                ))}
              </dl>
              <ul>
                {MODULOS.map(({ valor, nombre }) => {
                  const incluido = plan.modulos.includes(valor);
                  const Icono = incluido ? Check : Minus;
                  return (
                    <li key={valor} data-incluido={incluido}>
                      <Icono size={18} aria-hidden="true" /> {nombre}{!incluido && <span className="sr-only"> (no incluido)</span>}
                    </li>
                  );
                })}
              </ul>
              {medio && <a className="pg-boton" href={medio.demo}>Quiero el plan {plan.nombre}</a>}
            </article>
          );
        })}
      </div>
      {especial && (
        <div className="pg-especial">
          <div>
            <h3>¿Ninguno te queda?</h3>
            <p>Dinos cuántas sucursales, personas y socios tienes, y armamos un plan para tu gimnasio.</p>
          </div>
          <a className="pg-boton pg-boton--borde" href={especial.demo}>Pedir un plan a la medida</a>
        </div>
      )}
      {politica && <p className="pg-nota">Antes de contratar, lee la <Link to="/reembolsos">política de reembolso</Link>.</p>}
    </section>
  );
};

export default PlanesProducto;
