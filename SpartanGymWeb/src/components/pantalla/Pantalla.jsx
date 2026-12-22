import { useEffect, useId, useRef } from 'react';
import { AlertCircle, ArrowLeft, CheckCircle2, Search } from 'lucide-react';
import { claseEstado } from '../../utils/textos';
import { useFocoDialogo } from '../../utils/useFocoDialogo';
import './pantalla.css';

// Piezas de las pantallas de administración. Todas siguen el mismo orden: título, una acción
// principal, filtros y contenido. El formulario se abre en el lugar de la lista.

export const Pantalla = ({ children }) => <div className="pantalla workspace-page">{children}</div>;

/** Título de la pantalla y su única acción destacada. */
export const Encabezado = ({ titulo, detalle, children }) => (
  <header className="pantalla-encabezado">
    <div>
      <h2>{titulo}</h2>
      {detalle && <p>{detalle}</p>}
    </div>
    {children}
  </header>
);

export const Boton = ({ principal = false, peligro = false, icono: Icono, className = '', children, ...resto }) => (
  <button
    type="button"
    className={`pantalla-boton ${principal ? 'pantalla-boton--principal' : ''} ${peligro ? 'pantalla-boton--peligro' : ''} ${className}`}
    {...resto}
  >
    {Icono && <Icono size={18} aria-hidden="true" />}
    {children}
  </button>
);

/** Resultado de una acción. El error interrumpe al lector de pantalla; lo demás espera su turno. */
export const Aviso = ({ tipo = 'exito', children }) => (
  <p role={tipo === 'error' ? 'alert' : 'status'} className={`pantalla-aviso pantalla-aviso--${tipo}`}>
    {tipo === 'error' ? <AlertCircle size={18} aria-hidden="true" /> : <CheckCircle2 size={18} aria-hidden="true" />}
    <span>{children}</span>
  </p>
);

export const Filtros = ({ children }) => <div role="group" aria-label="Filtros" className="pantalla-filtros">{children}</div>;

export const Buscar = ({ etiqueta, valor, onCambio }) => (
  <label className="pantalla-buscar">
    <span className="sr-only">{etiqueta}</span>
    <Search size={18} aria-hidden="true" />
    <input type="search" value={valor} placeholder={etiqueta} autoComplete="off" onChange={(evento) => onCambio(evento.target.value)} />
  </label>
);

/** Pocas opciones a la vista: se elige una. `opciones` es una lista de { valor, etiqueta, icono }. */
export const Opciones = ({ etiqueta, opciones, valor, onCambio, visible = false }) => {
  const id = useId();
  return (
    <div role="group" aria-labelledby={id} className="pantalla-opciones">
      <span id={id} className={visible ? 'pantalla-etiqueta' : 'sr-only'}>{etiqueta}</span>
      <div>
        {opciones.map(({ valor: v, etiqueta: texto, icono: Icono }) => (
          <button key={v} type="button" aria-pressed={valor === v} onClick={() => onCambio(v)}>
            {Icono && <Icono size={16} aria-hidden="true" />}
            {texto}
          </button>
        ))}
      </div>
    </div>
  );
};

/**
 * Tabla que en celular pasa a filas apiladas, con el nombre de cada columna junto a su dato.
 * Los roles van escritos porque al cambiar `display` algunos navegadores dejan de tratarla como tabla.
 *
 * @param columnas [{ id, titulo, celda(fila), principal, ancho, silueta }]: la principal encabeza la fila
 *                 apilada; `silueta` es la forma de la celda mientras carga (ver Estados.jsx)
 */
export const Tabla = ({ etiqueta, columnas, filas, claveDe = (fila) => fila.id }) => (
  <table role="table" aria-label={etiqueta} className="pantalla-tabla">
    <thead role="rowgroup">
      <tr role="row">
        {columnas.map(({ id, titulo, ancho }) => <th key={id} role="columnheader" scope="col" style={ancho ? { width: ancho } : undefined}>{titulo}</th>)}
      </tr>
    </thead>
    <tbody role="rowgroup">
      {filas.map((fila) => (
        <tr key={claveDe(fila)} role="row">
          {columnas.map(({ id, titulo, celda, principal }) => (
            <td key={id} role="cell" className={principal ? 'es-principal' : ''}>
              {!principal && <span className="pantalla-tabla-titulo" aria-hidden="true">{titulo}</span>}
              <div>{celda(fila)}</div>
            </td>
          ))}
        </tr>
      ))}
    </tbody>
  </table>
);

/** Formulario a pantalla completa. Al abrirse, el foco va al título para que se anuncie. */
export const Formulario = ({ titulo, detalle, volver, onVolver, onSubmit, pie, children }) => {
  const tituloRef = useRef(null);
  useEffect(() => {
    tituloRef.current?.focus({ preventScroll: true });
    tituloRef.current?.scrollIntoView?.({ block: 'center' });
  }, []);

  return (
    <form noValidate onSubmit={onSubmit} className="pantalla workspace-page pantalla-formulario">
      <div>
        <button type="button" className="pantalla-volver" onClick={onVolver}>
          <ArrowLeft size={18} aria-hidden="true" /> {volver}
        </button>
        <h2 ref={tituloRef} tabIndex={-1}>{titulo}</h2>
        {detalle && <p>{detalle}</p>}
      </div>
      {children}
      <div className="pantalla-pie">{pie}</div>
    </form>
  );
};

export const Seccion = ({ titulo, detalle, children }) => {
  const id = useId();
  return (
    <section aria-labelledby={id} className="pantalla-seccion">
      <div className="pantalla-seccion-titulo">
        <h3 id={id}>{titulo}</h3>
        {detalle && <p>{detalle}</p>}
      </div>
      <div className="pantalla-campos">{children}</div>
    </section>
  );
};

/** Campo con su etiqueta, ayuda y error. `como` puede ser input, select o textarea. */
export const Campo = ({ etiqueta, como: Control = 'input', ayuda, error, opcional = false, ancho = false, accion, id: idPropio, children, ...resto }) => {
  const idNuevo = useId();
  const id = idPropio || idNuevo;
  const descripcion = [error && `${id}-error`, ayuda && `${id}-ayuda`].filter(Boolean).join(' ') || undefined;
  return (
    <div className={`pantalla-campo ${ancho ? 'es-ancho' : ''}`}>
      <div className="pantalla-campo-titulo">
        <label htmlFor={id}>{etiqueta}{opcional && <span> (opcional)</span>}</label>
        {accion}
      </div>
      <Control id={id} aria-invalid={Boolean(error)} aria-describedby={descripcion} {...resto}>{children}</Control>
      {error && <ErrorCampo id={`${id}-error`}>{error}</ErrorCampo>}
      {ayuda && <p id={`${id}-ayuda`} className="pantalla-ayuda">{ayuda}</p>}
    </div>
  );
};

export const ErrorCampo = ({ id, children }) => <p id={id} className="pantalla-error"><AlertCircle size={16} aria-hidden="true" /> {children}</p>;

export const Estado = ({ children }) => <span className={`pantalla-estado ${claseEstado(children)}`}>{children}</span>;

/** Diálogo con el foco dentro; se cierra con Escape o al tocar fuera. */
export const Dialogo = ({ titulo, detalle, onCerrar, children }) => {
  const id = useId();
  const dialogoRef = useFocoDialogo(onCerrar);
  return (
    <div className="pantalla-velo" onMouseDown={(evento) => { if (evento.target === evento.currentTarget) onCerrar(); }}>
      <div ref={dialogoRef} role="dialog" aria-modal="true" aria-labelledby={id} className="pantalla-dialogo">
        <div>
          <h3 id={id}>{titulo}</h3>
          {detalle && <p className="pantalla-nota">{detalle}</p>}
        </div>
        {children}
      </div>
    </div>
  );
};

/** Lleva el foco al primer campo con error, después de que React lo haya marcado. */
export const enfocarPrimerError = (contenedor) => window.setTimeout(() => {
  contenedor?.querySelector(':is(input,select,textarea,button)[aria-invalid="true"], [data-error] :is(input,button)')?.focus();
}, 0);
