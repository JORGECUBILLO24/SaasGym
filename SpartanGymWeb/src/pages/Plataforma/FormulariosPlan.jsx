import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { plataformaApi } from '../../services/api';
import { formatearMoneda } from '../../utils/configuracionApp';
import { CUPOS, MODULOS } from '../../utils/modulosPlan';
import { plural } from '../../utils/textos';
import { Campo, Casilla, Entrada, SelectorMoneda } from './Campos';
import Dialogo from './Dialogo';

const TODOS = MODULOS.map(({ valor }) => valor);
const limite = (texto) => (String(texto).trim() === '' ? null : Number(texto));
const alternar = (lista, valor, poner) => (poner ? [...lista, valor] : lista.filter((actual) => actual !== valor));

/** Crea un plan, o edita `plan` si viene. */
export const FormularioPlan = ({ plan, onHecho, onCerrar }) => {
  const [nombre, setNombre] = useState(plan?.nombre || '');
  const [descripcion, setDescripcion] = useState(plan?.descripcion || '');
  const [precio, setPrecio] = useState(String(plan?.precio ?? ''));
  const [moneda, setMoneda] = useState(plan?.moneda || 'USD');
  const [maximos, setMaximos] = useState(() => Object.fromEntries(CUPOS.map(({ enElPlan }) => [enElPlan, String(plan?.[enElPlan] ?? '')])));
  const [modulos, setModulos] = useState(plan?.modulos || TODOS);
  const [activo, setActivo] = useState(plan?.activo ?? true);
  const [publico, setPublico] = useState(plan?.publico ?? false);
  const [aplicarPrecio, setAplicarPrecio] = useState(false);
  const enUso = plan?.gimnasios > 0;
  const cambiaPrecio = enUso && (Number(precio) !== Number(plan.precio) || moneda !== plan.moneda);

  const enviar = async () => {
    const datos = {
      nombre: nombre.trim(),
      descripcion: descripcion.trim() || null,
      precio: Number(precio),
      moneda,
      ...Object.fromEntries(CUPOS.map(({ enElPlan }) => [enElPlan, limite(maximos[enElPlan])])),
      modulos,
      activo,
      publico,
      aplicarPrecio: Boolean(cambiaPrecio && aplicarPrecio),
    };
    await (plan ? plataformaApi.editarPlan(plan.id, datos) : plataformaApi.crearPlan(datos));
    onHecho(plan ? 'Plan guardado.' : `Plan creado: ${datos.nombre}.`);
  };

  return (
    <Dialogo titulo={plan ? `Editar ${plan.nombre}` : 'Crear plan'} textoEnviar={plan ? 'Guardar plan' : 'Crear plan'} onEnviar={enviar} onCerrar={onCerrar}>
      <Campo etiqueta="Nombre"><Entrada required maxLength={60} pattern=".*\S.*" title="Escribe el nombre del plan." value={nombre} onValor={setNombre} data-foco-inicial /></Campo>
      <Campo etiqueta="Descripción (opcional)"><Entrada maxLength={300} value={descripcion} onValor={setDescripcion} /></Campo>
      <div className="pf-dos">
        <Campo etiqueta="Precio al mes"><Entrada type="number" inputMode="decimal" required min={0} step={0.01} value={precio} onValor={setPrecio} /></Campo>
        <SelectorMoneda valor={moneda} onValor={setMoneda} />
      </div>
      {cambiaPrecio && (
        <Casilla marcada={aplicarPrecio} onCambio={setAplicarPrecio} titulo="Cambiarlo también a los que ya lo tienen"
          detalle="Solo a los que pagan el precio de este plan. Quien tiene un precio especial lo conserva." />
      )}
      <fieldset className="pf-pila-corta">
        <legend className="pf-h2">Hasta cuántos</legend>
        <p className="pf-nota">Deja vacío lo que no tenga límite. El personal cuenta a los administradores.</p>
        <div className="pf-tres">
          {CUPOS.map(({ enElPlan, nombre: etiqueta }) => (
            <Campo key={enElPlan} etiqueta={etiqueta}>
              <Entrada type="number" min={1} max={1000000} step={1} placeholder="Sin límite" value={maximos[enElPlan]}
                onValor={(valor) => setMaximos((actuales) => ({ ...actuales, [enElPlan]: valor }))} />
            </Campo>
          ))}
        </div>
      </fieldset>
      <fieldset>
        <legend className="pf-h2">Qué incluye</legend>
        <p className="pf-nota">Socios, membresías, entrada con QR, personal, sucursales y mensajes van siempre.</p>
        {MODULOS.map(({ valor, nombre: titulo, detalle }) => (
          <Casilla key={valor} marcada={modulos.includes(valor)} onCambio={(poner) => setModulos((lista) => alternar(lista, valor, poner))} titulo={titulo} detalle={detalle} />
        ))}
      </fieldset>
      <Casilla marcada={activo} onCambio={setActivo} titulo="Se ofrece" detalle="Si lo quitas, no se puede asignar a más gimnasios. Quien lo tiene lo conserva." />
      <Casilla marcada={publico} onCambio={setPublico} titulo="Se ve en la página principal" detalle="Con su precio, para cualquiera. Déjalo sin marcar si es un plan especial para clientes elegidos." />
      {publico && !activo && <p role="status" className="pf-aviso">Mientras no se ofrezca, no sale en la página principal.</p>}
      {enUso && (
        <p className="pf-nota">
          Lo tiene {plural(plan.gimnasios, 'gimnasio', 'gimnasios')}. Los límites y lo que incluye cambian para ellos al guardar;
          si alguno queda pasado, no se le borra nada.
        </p>
      )}
    </Dialogo>
  );
};

export const EliminarPlan = ({ plan, onHecho, onCerrar }) => {
  const enviar = async () => {
    await plataformaApi.eliminarPlan(plan.id);
    onHecho(`Plan eliminado: ${plan.nombre}.`);
  };
  return (
    <Dialogo titulo={`¿Eliminar ${plan.nombre}?`} textoEnviar="Sí, eliminar" textoEnviando="Eliminando…" peligro onEnviar={enviar} onCerrar={onCerrar}>
      <p>Ningún gimnasio lo tiene. También se eliminan las promociones que eran solo para él. No se puede deshacer.</p>
    </Dialogo>
  );
};

/** El plan de un gimnasio y lo que se le da de más. */
export const CambiarPlan = ({ gimnasio, onHecho, onCerrar }) => {
  const actual = gimnasio.plan;
  const [planes, setPlanes] = useState(null);
  const [error, setError] = useState(false);
  const [planId, setPlanId] = useState(actual.id || '');
  const [adicionales, setAdicionales] = useState(() => Object.fromEntries(CUPOS.map(({ campo }) => [campo, String(actual[campo].adicionales)])));
  const [modulos, setModulos] = useState(actual.modulosAdicionales);
  const [cobrarPlan, setCobrarPlan] = useState(true);

  const pedir = useCallback(
    () => plataformaApi.planes().then((lista) => { setPlanes(lista); setError(false); }).catch(() => setError(true)), [],
  );
  useEffect(() => { void pedir(); }, [pedir]);

  const plan = planes?.find(({ id }) => id === planId);
  const { precioBase, monedaCobro } = gimnasio.suscripcion;
  const pagaOtroPrecio = plan && (Number(precioBase) !== Number(plan.precio) || monedaCobro !== plan.moneda);
  const pasados = plan ? CUPOS.filter(({ campo, enElPlan }) => plan[enElPlan] !== null
    && gimnasio.plan[campo].usados > plan[enElPlan] + Number(adicionales[campo])) : [];
  const faltantes = plan ? MODULOS.filter(({ valor }) => !plan.modulos.includes(valor)) : [];

  const elegir = (id) => {
    setPlanId(id);
    // Al mismo plan se entra a darle algo de más: su precio no se toca sin pedirlo.
    setCobrarPlan(id !== actual.id);
  };
  const enviar = async () => {
    await plataformaApi.cambiarPlan(gimnasio.id, plan ? {
      planId,
      ...Object.fromEntries(CUPOS.map(({ campo, enElPlan, adicional }) => [adicional, plan[enElPlan] === null ? 0 : Number(adicionales[campo])])),
      modulosAdicionales: modulos.filter((valor) => !plan.modulos.includes(valor)),
      usarPrecioDelPlan: Boolean(pagaOtroPrecio && cobrarPlan),
    } : { planId: null });
    onHecho('Plan guardado.');
  };

  return (
    <Dialogo titulo={`Plan de ${gimnasio.nombre}`} textoEnviar="Guardar plan" deshabilitado={!planes} onEnviar={enviar} onCerrar={onCerrar}>
      {error && <p role="alert" className="pf-error">No se pudieron cargar los planes. <button type="button" onClick={pedir} className="pf-enlace">Reintentar</button></p>}
      {!planes && !error && <p role="status" className="pf-suave">Cargando planes…</p>}
      {planes && (
        <>
          <Campo etiqueta="Plan">
            <select value={planId} onChange={(evento) => elegir(evento.target.value)} className="pf-entrada" data-foco-inicial>
              <option value="">Sin plan: sin límites y con todo</option>
              {planes.filter(({ id, activo }) => activo || id === actual.id).map(({ id, nombre, precio, moneda }) => (
                <option key={id} value={id}>{nombre}, {formatearMoneda(precio, moneda)} al mes</option>
              ))}
            </select>
          </Campo>
          {planes.length === 0 && <p className="pf-nota">Todavía no hay planes. <Link to="/plataforma/planes" className="pf-enlace">Crea el primero</Link></p>}
        </>
      )}
      {plan && (
        <>
          {pagaOtroPrecio && (
            <Casilla marcada={cobrarPlan} onCambio={setCobrarPlan} titulo={`Cobrarle ${formatearMoneda(plan.precio, plan.moneda)} al mes`}
              detalle={`Ahora su precio base es ${formatearMoneda(precioBase, monedaCobro)}. Los extras se conservan.`} />
          )}
          <fieldset className="pf-pila-corta">
            <legend className="pf-h2">Darle de más</legend>
            <p className="pf-nota">Se suma a lo de su plan. No cambia el precio: para cobrarlo, agrega un extra en «Cambiar precio».</p>
            <div className="pf-tres">
              {CUPOS.map(({ campo, nombre, enElPlan }) => (
                <Campo key={campo} etiqueta={nombre}>
                  {plan[enElPlan] === null
                    ? <input disabled value="Sin límite" className="pf-entrada" />
                    : <Entrada type="number" required min={0} max={100000} step={1} value={adicionales[campo]} onValor={(valor) => setAdicionales((actuales) => ({ ...actuales, [campo]: valor }))} />}
                </Campo>
              ))}
            </div>
            {faltantes.map(({ valor, nombre, detalle }) => (
              <Casilla key={valor} marcada={modulos.includes(valor)} onCambio={(poner) => setModulos((lista) => alternar(lista, valor, poner))} titulo={nombre} detalle={detalle} />
            ))}
          </fieldset>
          {pasados.length > 0 && (
            <p role="status" className="pf-aviso">
              Ya usa más de lo que permite en: {pasados.map(({ nombre }) => nombre.toLowerCase()).join(', ')}. No se le borra nada, pero no podrá agregar más.
            </p>
          )}
        </>
      )}
    </Dialogo>
  );
};
