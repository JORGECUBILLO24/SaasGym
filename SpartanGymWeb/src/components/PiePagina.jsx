import { Link } from 'react-router-dom';
import './piePagina.css';

/** Un destino que empieza por / es del sitio; sin destino, se ve atenuado y no es un enlace. */
const Enlace = ({ texto, destino }) => {
  if (!destino) return <span className="pie-apagado">{texto}</span>;
  return destino.startsWith('/') ? <Link to={destino}>{texto}</Link> : <a href={destino}>{texto}</a>;
};

/**
 * El pie de las páginas públicas: siempre oscuro, con el color de `--pie-acento`.
 * columnas: [{ titulo, enlaces: [[texto, destino]], ancha }]; `ancha` ocupa toda la fila en el teléfono.
 */
const PiePagina = ({ marca, columnas, derechos, cierre }) => (
  <footer className="pie">
    <div className="pie-ancho">
      <div className="pie-principal">
        <div className="pie-marca">{marca}</div>
        <div className="pie-columnas">
          {columnas.map(({ titulo, enlaces, ancha }) => (
            <nav key={titulo} aria-label={titulo} data-ancha={ancha ? '' : undefined}>
              <h2 className="pie-titulo">{titulo}</h2>
              <ul>
                {enlaces.map(([texto, destino]) => <li key={texto}><Enlace texto={texto} destino={destino} /></li>)}
              </ul>
            </nav>
          ))}
        </div>
      </div>
      <div className="pie-final">
        <p>{derechos}</p>
        {cierre}
      </div>
    </div>
  </footer>
);

export default PiePagina;
