import { useEffect, useId, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, ArrowLeft, Check, Circle, Eye, EyeOff, LoaderCircle, Lock } from 'lucide-react';
import { REQUISITOS_CLAVE } from '../../utils/claves';
import { MENSAJE_ACTIVANDO } from '../../utils/despertarApi';
import { FOTOS } from '../../utils/fotosGimnasio';
import './acceso.css';
import SimboloMarca from '../SimboloMarca';

/** Piezas de las pantallas de acceso: entrar, registrarse, restablecer y cambiar la contraseña. */

const Marca = ({ marca }) => (
  <span className="acceso-marca">
    {marca.esProducto && <SimboloMarca medida={36} />}
    {marca.logo ? <img src={marca.logo} alt={marca.nombre} /> : <span>{marca.nombre}</span>}
  </span>
);

/** El «Fondo de acceso» del gimnasio, o una foto de gimnasio con su color encima. */
const Foto = ({ propia, foto }) => {
  const [fallida, setFallida] = useState('');
  const usaPropia = propia && propia !== fallida;
  return (
    <img
      className="acceso-foto"
      data-propia={usaPropia ? '' : undefined}
      src={usaPropia ? propia : foto.src}
      style={usaPropia ? undefined : { '--encuadre': foto.encuadre, '--encuadre-banda': foto.encuadreBanda }}
      alt=""
      onError={() => usaPropia && setFallida(propia)}
    />
  );
};

/**
 * Banda de la marca (arriba en celular, a la izquierda en computadora) y el formulario al lado. `frase` va
 * sin punto final: lo pone la banda, con el color de la marca. `apoyo` explica la pantalla en una línea.
 */
export const MarcoAcceso = ({ marca, titulo, descripcion, frase, apoyo, volver, paso, foto = FOTOS.dominadas, children }) => {
  const encabezado = useRef(null);
  const pasoAnterior = useRef(paso);

  // Al cambiar de paso el foco pasa al título nuevo: con lector de pantalla o teclado se nota el cambio.
  useEffect(() => {
    if (pasoAnterior.current === paso) return;
    pasoAnterior.current = paso;
    encabezado.current?.focus();
  }, [paso]);

  return (
    <main className="acceso" style={marca.estilo}>
      <div className="acceso-banda superficie-oscura">
        <Foto propia={marca.fondo} foto={foto} />
        <Marca marca={marca} />
        <div className="acceso-frase">
          <p>{frase}<span>.</span></p>
          {apoyo && <p>{apoyo}</p>}
        </div>
      </div>
      <div className="acceso-contenido">
        {volver && <Link className="acceso-volver" to={volver}><ArrowLeft size={18} aria-hidden="true" />Volver al inicio</Link>}
        <div className="acceso-cuerpo">
          <h1 ref={encabezado} tabIndex={-1}>{titulo}</h1>
          {descripcion && <p className="acceso-descripcion">{descripcion}</p>}
          {children}
        </div>
      </div>
    </main>
  );
};

/** Etiqueta, control, ayuda y error debajo. `children` recibe los atributos que unen todo. */
const Campo = ({ id: idPropio, etiqueta, opcional, ayuda, error, children }) => {
  const idGenerado = useId();
  const id = idPropio || idGenerado;
  const descrito = [error && `${id}-error`, ayuda && `${id}-ayuda`].filter(Boolean).join(' ') || undefined;
  return (
    <div className="acceso-campo">
      <label htmlFor={id}>{etiqueta}{opcional && <span> (opcional)</span>}</label>
      {children({ id, 'aria-invalid': Boolean(error), 'aria-describedby': descrito })}
      {error && <p id={`${id}-error`} className="acceso-campo-error"><AlertCircle size={16} aria-hidden="true" />{error}</p>}
      {ayuda && <div id={`${id}-ayuda`} className="acceso-ayuda">{ayuda}</div>}
    </div>
  );
};

/** El control con su icono, que solo adorna: la etiqueta ya dice qué va en el campo. */
const ConIcono = ({ icono: Icono, children }) => (
  <div className="acceso-control">
    <Icono size={18} aria-hidden="true" />
    {children}
  </div>
);

export const CampoTexto = ({ id, etiqueta, opcional, ayuda, error, icono, onChange, ...resto }) => (
  <Campo id={id} etiqueta={etiqueta} opcional={opcional} ayuda={ayuda} error={error}>
    {(atributos) => {
      const control = <input {...resto} {...atributos} onChange={(e) => onChange(e.target.value)} />;
      return icono ? <ConIcono icono={icono}>{control}</ConIcono> : control;
    }}
  </Campo>
);

export const CampoSelector = ({ id, etiqueta, opcional, error, onChange, children, ...resto }) => (
  <Campo id={id} etiqueta={etiqueta} opcional={opcional} error={error}>
    {(atributos) => <select {...resto} {...atributos} onChange={(e) => onChange(e.target.value)}>{children}</select>}
  </Campo>
);

/** Contraseña con botón para verla. Con `conRequisitos`, la lista se va cumpliendo al escribir. */
export const CampoClave = ({ id, etiqueta, error, value, onChange, conRequisitos = false, autoComplete = 'new-password', ...resto }) => {
  const [visible, setVisible] = useState(false);
  const requisitos = conRequisitos && (
    <ul className="acceso-requisitos" aria-label="La contraseña necesita">
      {REQUISITOS_CLAVE.map(({ texto, cumple }) => {
        const listo = cumple(value);
        return (
          <li key={texto} data-listo={listo}>
            {listo ? <Check size={16} aria-hidden="true" /> : <Circle size={16} aria-hidden="true" />}
            {texto}
            <span className="sr-only">{listo ? ': listo' : ': falta'}</span>
          </li>
        );
      })}
    </ul>
  );
  return (
    <Campo id={id} etiqueta={etiqueta} error={error} ayuda={requisitos}>
      {(atributos) => (
        <div className="acceso-control acceso-clave">
          <Lock size={18} aria-hidden="true" />
          <input
            {...resto}
            {...atributos}
            type={visible ? 'text' : 'password'}
            autoComplete={autoComplete}
            autoCapitalize="none"
            spellCheck={false}
            value={value}
            onChange={(e) => onChange(e.target.value)}
          />
          <button type="button" onClick={() => setVisible(!visible)} aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}>
            {visible ? <EyeOff size={20} aria-hidden="true" /> : <Eye size={20} aria-hidden="true" />}
          </button>
        </div>
      )}
    </Campo>
  );
};

/** Error que no es de un campo: conexión, permisos, credenciales. */
export const AvisoError = ({ children }) => (
  <div role="alert" className="acceso-aviso acceso-aviso--error">
    <AlertCircle size={20} aria-hidden="true" />
    <div>{children}</div>
  </div>
);

/** El servidor se apaga tras un rato sin uso y tarda en volver: no es un error y la página sigue sola. */
export const AvisoServidor = () => (
  <div role="status" className="acceso-aviso">
    <LoaderCircle size={20} aria-hidden="true" className="acceso-giro" />
    <div>
      <p><strong>{MENSAJE_ACTIVANDO}</strong></p>
      <p>No cierres la página: podrás seguir en cuanto responda.</p>
    </div>
  </div>
);

export const BotonAcceso = ({ ocupado = false, children, ...resto }) => (
  <button type="submit" {...resto} className="acceso-boton" disabled={resto.disabled || ocupado}>
    {ocupado && <LoaderCircle size={20} aria-hidden="true" className="acceso-giro" />}
    {children}
  </button>
);
