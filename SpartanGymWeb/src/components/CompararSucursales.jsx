import { useCallback, useState } from 'react';
import { reportesApi } from '../services/api';
import { useCarga } from '../utils/useCarga';
import { AvisoCarga, ErrorCarga } from './pantalla/Estados';
import { Boton, Tabla } from './pantalla/Pantalla';

const variacion = (valor) => {
  if (valor == null) return <span className="pantalla-nota">Sin mes anterior</span>;
  if (valor === 0) return 'Igual';
  return <span className={valor > 0 ? 'text-ok' : 'text-aviso'}>{valor > 0 ? '+' : '−'}{Math.abs(valor)} %</span>;
};

/**
 * Cómo va cada sucursal este mes, una junto a otra. Solo para administración: la API no da estas
 * cifras a nadie más. Una sucursal que no responda lo dice en su fila y no tapa a las demás.
 *
 * @param stockBajo cuántos productos por reponer hay en cada una: { [sucursalId]: n }; null si no se pudo saber
 */
const CompararSucursales = ({ sucursales, stockBajo, formatearMonto, onElegir }) => {
  const [filas, setFilas] = useState([]);
  const cargar = useCallback(async () => {
    const respuestas = await Promise.allSettled(sucursales.map(({ id }) => reportesApi.deSucursal(id)));
    if (respuestas.every(({ status }) => status === 'rejected')) throw respuestas[0].reason;
    setFilas(sucursales.map((sucursal, i) => ({ ...sucursal, cifras: respuestas[i].status === 'fulfilled' ? respuestas[i].value : null })));
  }, [sucursales]);
  const carga = useCarga(cargar);
  const conCifras = (celda) => (fila) => (fila.cifras ? celda(fila.cifras) : <span className="text-error">No se pudo cargar</span>);

  const columnas = [
    { id: 'sucursal', titulo: 'Sucursal', principal: true, ancho: '30%', celda: (fila) => <strong>{fila.nombre}</strong> },
    { id: 'ingresos', titulo: 'Ingresos del mes', celda: conCifras((c) => <strong className="tabular-nums">{formatearMonto(c.ingresosMes)}</strong>) },
    { id: 'variacion', titulo: 'Contra el mes pasado', celda: conCifras((c) => variacion(c.variacionIngresos)) },
    { id: 'socios', titulo: 'Socios activos', celda: conCifras((c) => c.sociosActivos) },
    { id: 'stock', titulo: 'Por reponer', celda: (fila) => (stockBajo ? stockBajo[fila.id] || 0 : '—') },
    { id: 'ver', titulo: 'Detalle', celda: (fila) => <Boton aria-label={`Ver solo ${fila.nombre}`} onClick={() => onElegir(fila.id)}>Ver</Boton> },
  ];

  return (
    <section className="pantalla pantalla-panel" aria-label="Cómo va cada sucursal" aria-busy={carga.estado === 'cargando'}>
      <h3 className="mb-3">Cómo va cada sucursal</h3>
      {carga.estado === 'cargando' ? <><AvisoCarga>Cargando sucursales…</AvisoCarga><p className="pantalla-vacio" aria-hidden="true">…</p></>
        : carga.estado === 'error' ? <ErrorCarga titulo="No se pudieron comparar las sucursales" detalle={carga.detalle} onReintentar={carga.reintentar} />
          : <Tabla etiqueta="Sucursales este mes" columnas={columnas} filas={filas} />}
    </section>
  );
};

export default CompararSucursales;
