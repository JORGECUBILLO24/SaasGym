import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Menu, X } from 'lucide-react';
import { CONTACTO_PRODUCTO, DESCRIPCION_PRODUCTO, LEMA_PRODUCTO, NOMBRE_PRODUCTO, mediosDeContacto } from '../../utils/marcaProducto';
import './producto.css';

/** El símbolo no lleva letras: si cambia el nombre, sigue sirviendo. */
const Marca = () => (
  <Link to="/" className="pg-marca" aria-label={`${NOMBRE_PRODUCTO}, inicio`}>
    <svg viewBox="0 0 32 32" width="32" height="32" aria-hidden="true">
      <rect width="32" height="32" rx="7" fill="var(--pg-boton)" />
      <path d="M12 16h8M10 9v14M22 9v14M6.5 12v8M25.5 12v8" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round" />
    </svg>
    <span>{NOMBRE_PRODUCTO}</span>
  </Link>
);

/** Solo existe si hay a dónde escribir. */
export const BotonDemo = ({ contacto, className = '' }) => {
  const [medio] = mediosDeContacto(contacto);
  if (!medio) return null;
  return <a className={`pg-boton ${className}`} href={medio.demo}>Pedir una demo</a>;
};

const Pie = ({ contacto }) => {
  const hayContacto = mediosDeContacto(contacto).length > 0;
  const columnas = [
    { titulo: 'Producto', enlaces: [['Funciones', '/#funciones'], ['Cómo empezar', '/#como-empezar'], ['App', '/#app']] },
    { titulo: 'Cuenta', enlaces: [['Iniciar sesión', '/login']] },
    { titulo: 'Ayuda', enlaces: [['Preguntas frecuentes', '/#preguntas'], hayContacto && ['Contacto', '/#contacto']].filter(Boolean) },
  ];
  const legales = [['Privacidad', '/privacidad'], ['Términos', '/terminos'], ['Cookies', '/cookies'], hayContacto && ['Contacto', '/#contacto']].filter(Boolean);

  return (
    <footer className="pg-pie">
      <div className="pg-ancho pg-pie-principal">
        <div className="pg-pie-marca">
          <Marca />
          <p className="pg-pie-lema">{LEMA_PRODUCTO}</p>
          <p className="pg-pie-descripcion">{DESCRIPCION_PRODUCTO}</p>
          <BotonDemo contacto={contacto} />
        </div>
        <div className="pg-pie-columnas">
          {columnas.map(({ titulo, enlaces }) => (
            <nav key={titulo} aria-label={titulo}>
              <h2>{titulo}</h2>
              <ul>
                {enlaces.map(([texto, destino]) => <li key={texto}><Link to={destino}>{texto}</Link></li>)}
              </ul>
            </nav>
          ))}
        </div>
      </div>
      <div className="pg-pie-final">
        <div className="pg-ancho">
          <p>© {new Date().getFullYear()} {NOMBRE_PRODUCTO}</p>
          <ul aria-label="Información legal">
            {legales.map(([texto, destino]) => <li key={texto}><Link to={destino}>{texto}</Link></li>)}
          </ul>
        </div>
      </div>
    </footer>
  );
};

const SECCIONES = [['Funciones', '/#funciones'], ['Cómo empezar', '/#como-empezar'], ['Preguntas', '/#preguntas']];

/** Cabecera y pie de las páginas del producto: la portada y las legales. */
const Marco = ({ children, contacto = CONTACTO_PRODUCTO }) => {
  const [menuAbierto, setMenuAbierto] = useState(false);
  const botonMenu = useRef(null);
  const { hash } = useLocation();

  // El navegador no baja solo a la sección cuando se llega desde otra página del sitio.
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView();
  }, [hash]);

  return (
    <div className="pg">
      <a className="pg-saltar" href="#contenido">Saltar al contenido</a>
      <header
        className="pg-cabecera"
        onKeyDown={(evento) => {
          if (evento.key !== 'Escape' || !menuAbierto) return;
          setMenuAbierto(false);
          botonMenu.current?.focus();
        }}
      >
        <div className="pg-ancho">
          <Marca />
          <nav id="pg-menu" aria-label="Secciones" data-abierto={menuAbierto}>
            {SECCIONES.map(([texto, destino]) => (
              <Link key={texto} to={destino} onClick={() => setMenuAbierto(false)}>{texto}</Link>
            ))}
          </nav>
          <Link className="pg-entrar" to="/login">Iniciar sesión</Link>
          <BotonDemo contacto={contacto} className="pg-solo-ancho" />
          <button
            ref={botonMenu}
            type="button"
            className="pg-boton-menu"
            aria-controls="pg-menu"
            aria-expanded={menuAbierto}
            aria-label={menuAbierto ? 'Cerrar menú' : 'Abrir menú'}
            onClick={() => setMenuAbierto(!menuAbierto)}
          >
            {menuAbierto ? <X size={22} aria-hidden="true" /> : <Menu size={22} aria-hidden="true" />}
          </button>
        </div>
      </header>
      <main id="contenido" tabIndex={-1}>{children}</main>
      <Pie contacto={contacto} />
    </div>
  );
};

export default Marco;
