import { useCallback, useEffect, useRef, useState } from 'react';
import { Plus } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { formatearMoneda } from '../../utils/configuracionApp';
import { MODULOS, nombreModulo } from '../../utils/modulosPlan';
import Estado from './Estado';
import { EliminarPlan, FormularioPlan } from './FormulariosPlan';

const numero = new Intl.NumberFormat('en-US');
const tope = (maximo) => (maximo === null ? 'Sin límite' : numero.format(maximo));
const partes = (modulos) => {
  if (modulos.length === MODULOS.length) return 'Todo';
  return modulos.map(nombreModulo).join(', ') || 'Solo lo básico';
};

/** Los planes que se venden: lo que cuestan, hasta dónde llegan y qué traen. */
const PlanesPlataforma = () => {
  const [planes, setPlanes] = useState(null);
  const [error, setError] = useState(false);
  const [aviso, setAviso] = useState('');
  const [abierto, setAbierto] = useState(null);
  const avisoRef = useRef(null);

  const pedir = useCallback(
    () => plataformaApi.planes().then((lista) => { setPlanes(lista); setError(false); }).catch(() => setError(true)), [],
  );
  useEffect(() => { void pedir(); }, [pedir]);
  // El botón que abrió el diálogo puede ya no existir: el foco pasa a lo que se hizo.
  useEffect(() => { if (aviso) avisoRef.current?.focus(); }, [aviso]);

  const abrir = (nombre, plan) => { setAviso(''); setAbierto({ nombre, plan }); };
  const cerrar = (revisar) => {
    setAbierto(null);
    if (revisar) void pedir();
  };
  const alTerminar = (mensaje) => {
    setAbierto(null);
    setAviso(mensaje);
    void pedir();
  };

  return (
    <div className="pf-pila">
      <div className="pf-titular">
        <h1 className="pf-h1">Planes</h1>
        {planes && <button type="button" onClick={() => abrir('editar')} className="pf-boton pf-boton-principal"><Plus size={16} aria-hidden="true" /> Crear plan</button>}
      </div>
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">No se pudieron cargar los planes.</p>
          <button type="button" onClick={pedir} className="pf-boton">Reintentar</button>
        </div>
      )}
      {aviso && <p ref={avisoRef} tabIndex={-1} role="status" className="pf-aviso">{aviso}</p>}
      {!planes && !error && <p role="status" className="pf-suave">Cargando planes…</p>}
      {planes?.length === 0 && (
        <p className="pf-panel">
          Todavía no hay planes. Mientras un gimnasio no tenga uno, no tiene límites y usa todo.
        </p>
      )}
      {planes?.length > 0 && (
        <div className="pf-panel pf-tabla-marco">
          <table role="table" aria-label="Planes" className="pf-tabla pf-tabla-planes">
            <thead role="rowgroup">
              <tr role="row">
                {['Plan', 'Precio al mes', 'Sucursales', 'Personal', 'Socios', 'Incluye', 'Gimnasios'].map((columna) => (
                  <th key={columna} role="columnheader" scope="col">{columna}</th>
                ))}
                <th role="columnheader" scope="col"><span className="sr-only">Acciones</span></th>
              </tr>
            </thead>
            <tbody role="rowgroup">
              {planes.map((plan) => (
                <tr key={plan.id} role="row">
                  <td role="cell">
                    <strong>{plan.nombre}</strong>
                    {plan.descripcion && <small>{plan.descripcion}</small>}
                    {!plan.activo && <Estado etiqueta="Ya no se ofrece" tono="neutro" />}
                  </td>
                  <td role="cell" data-etiqueta="Precio al mes" className="pf-cifra">{formatearMoneda(plan.precio, plan.moneda)}</td>
                  <td role="cell" data-etiqueta="Sucursales" className="pf-cifra">{tope(plan.maxSucursales)}</td>
                  <td role="cell" data-etiqueta="Personal" className="pf-cifra">{tope(plan.maxPersonal)}</td>
                  <td role="cell" data-etiqueta="Socios" className="pf-cifra">{tope(plan.maxSocios)}</td>
                  <td role="cell" data-etiqueta="Incluye">{partes(plan.modulos)}</td>
                  <td role="cell" data-etiqueta="Gimnasios" className="pf-cifra">{numero.format(plan.gimnasios)}</td>
                  <td role="cell">
                    <div className="pf-acciones">
                      <button type="button" onClick={() => abrir('editar', plan)} aria-label={`Editar ${plan.nombre}`} className="pf-boton pf-boton-chico">Editar</button>
                      {plan.gimnasios === 0 && (
                        <button type="button" onClick={() => abrir('eliminar', plan)} aria-label={`Eliminar ${plan.nombre}`} className="pf-boton pf-boton-chico pf-boton-quitar">Eliminar</button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {abierto?.nombre === 'editar' && <FormularioPlan plan={abierto.plan} onHecho={alTerminar} onCerrar={cerrar} />}
      {abierto?.nombre === 'eliminar' && <EliminarPlan plan={abierto.plan} onHecho={alTerminar} onCerrar={cerrar} />}
    </div>
  );
};

export default PlanesPlataforma;
