import { useEffect, useRef, useState } from 'react';
import { CloudOff, RotateCw, SearchX } from 'lucide-react';
import { Boton, Tabla } from './Pantalla';
import './estados.css';

// Los tres estados de una pantalla sin contenido a la vista: vacío, carga y error.

const Mensaje = ({ icono: Icono, titulo, detalle, accion, ...resto }) => (
  <div className="estado" {...resto}>
    <span className="estado-icono" aria-hidden="true"><Icono size={26} /></span>
    <h3>{titulo}</h3>
    {detalle && <p>{detalle}</p>}
    {accion}
  </div>
);

/** Aún no hay nada: qué va aquí y un botón para empezar. */
export const Vacio = ({ icono, titulo, detalle, accion }) => <Mensaje icono={icono} titulo={titulo} detalle={detalle} accion={accion} />;

/** Qué pasó y un botón para reintentar. */
export const ErrorCarga = ({ titulo, detalle, onReintentar }) => (
  <Mensaje role="alert" icono={CloudOff} titulo={titulo} detalle={detalle} accion={<Boton icono={RotateCw} onClick={onReintentar}>Reintentar</Boton>} />
);

/** Se anuncia al empezar y, si tarda, explica por qué. No ocupa lugar para no mover la silueta. */
export const AvisoCarga = ({ children }) => {
  const [tarda, setTarda] = useState(false);
  useEffect(() => {
    const espera = window.setTimeout(() => setTarda(true), 6000);
    return () => window.clearTimeout(espera);
  }, []);
  return (
    <p role="status" className={tarda ? 'estado-tarda' : 'sr-only'}>
      {tarda ? 'Está tardando más de lo normal. El servidor puede estar arrancando.' : children}
    </p>
  );
};

/** Silueta de una celda: 'texto', 'doble' (dos líneas), 'foto' (foto y dos líneas),
 * 'etiqueta', 'campo', 'boton' o 'boton-ancho'. */
const Silueta = ({ tipo = 'texto' }) => (
  <span className={`silueta silueta--${tipo}`}>
    {tipo === 'foto' && <span />}
    {tipo === 'doble' || tipo === 'foto' ? <span className="silueta-lineas"><span /><span /></span> : <span />}
  </span>
);

const FILAS_SILUETA = Array.from({ length: 4 }, (_, id) => ({ id }));

const TablaSilueta = ({ columnas }) => (
  <div aria-hidden="true">
    <Tabla filas={FILAS_SILUETA} columnas={columnas.map((c) => ({ ...c, celda: () => <Silueta tipo={c.silueta || (c.principal ? 'doble' : 'texto')} /> }))} />
  </div>
);

/**
 * La lista de una pantalla con todos sus estados. La sección no se desmonta al pasar de uno a otro,
 * así que al reintentar o quitar los filtros el foco se queda en ella.
 *
 * @param carga     lo que devuelve useCarga
 * @param nombre    cómo se llama lo que se lista, en plural («rutinas»)
 * @param filas     las filas que pasan los filtros; `total`, cuántas hay en realidad
 * @param vacio     { icono, titulo, detalle, accion }
 */
export const Lista = ({ carga, nombre, etiqueta, columnas, filas, total, vacio, onQuitarFiltros, children }) => {
  const seccion = useRef(null);
  const enfocar = () => seccion.current?.focus({ preventScroll: true });

  return (
    <section ref={seccion} tabIndex={-1} className="pantalla-panel estado-seccion" aria-label={`Lista de ${nombre}`} aria-busy={carga.estado === 'cargando'}>
      {carga.estado === 'cargando' ? <><AvisoCarga>Cargando {nombre}…</AvisoCarga><TablaSilueta columnas={columnas} /></>
        : carga.estado === 'error' ? <ErrorCarga titulo={`No se pudo cargar la lista de ${nombre}`} detalle={carga.detalle} onReintentar={() => { enfocar(); carga.reintentar(); }} />
          : !total ? <Vacio {...vacio} />
            : !filas.length ? <Vacio icono={SearchX} titulo="Sin resultados" detalle="Nada coincide con los filtros elegidos." accion={<Boton onClick={() => { enfocar(); onQuitarFiltros(); }}>Quitar filtros</Boton>} />
              : <><Tabla etiqueta={etiqueta} columnas={columnas} filas={filas} />{children}</>}
    </section>
  );
};
