import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ArrowUp, Menu, X } from 'lucide-react';
import PiePagina from '../../components/PiePagina';
import { CONTACTO_PRODUCTO, LEMA_PRODUCTO, NOMBRE_PRODUCTO, mediosDeContacto } from '../../utils/marcaProducto';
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
  const medios = mediosDeContacto(contacto);
  const enlaceDe = (tipo) => medios.find((medio) => medio.tipo === tipo)?.enlace;
  const columnas = [
    { titulo: 'Producto', enlaces: [['Cómo funciona', '/#funciones'], ['Cómo empezar', '/#como-empezar'], ['App para Android', '/#app'], ['Iniciar sesión', '/login']] },
    { titulo: 'Funciones', enlaces: [['Socios y membresías', '/#socios'], ['Entrada con QR', '/#entrada'], ['Ventas e inventario', '/#ventas'], ['Rutinas', '/#app']] },
    // Sin contacto puesto no llevan a nada: se ven atenuados hasta que se llene CONTACTO_PRODUCTO.
    { titulo: 'Soporte', enlaces: [['Preguntas frecuentes', '/#preguntas'], ['Contacto', medios.length > 0 && '/#contacto'], ['WhatsApp', enlaceDe('WhatsApp')], ['Correo', enlaceDe('Correo')]] },
    { titulo: 'Legal', enlaces: [['Privacidad', '/privacidad'], ['Términos y condiciones', '/terminos'], ['Cookies', '/cookies']] },
  ];

  return (
    <PiePagina
      columnas={columnas}
      derechos={`© ${new Date().getFullYear()} ${NOMBRE_PRODUCTO}. Todos los derechos reservados.`}
      cierre={<a href="#">Volver arriba <ArrowUp size={16} aria-hidden="true" /></a>}
      marca={(
        <>
          <Link to="/" className="pie-nombre">{NOMBRE_PRODUCTO}</Link>
          <p className="pie-lema">{LEMA_PRODUCTO}</p>
          <p className="pie-texto">Socios, membresías, entrada con QR, ventas y rutinas para gimnasios de Nicaragua.</p>
          <BotonDemo contacto={contacto} />
        </>
      )}
    />
  );
};

const SECCIONES = [['Funciones', '/#funciones'], ['Cómo empezar', '/#como-empezar'], ['Preguntas', '/#preguntas']];

/** Cabecera y pie de las páginas del producto: la portada y las legales. */
const Marco = ({ children, contacto = CONTACTO_PRODUCTO }) => {
  const [menuAbierto, setMenuAbierto] = useState(false);
  const botonMenu = useRef(null);
  const { hash, key } = useLocation();

  // El navegador no baja solo a la sección cuando se llega desde otra página del sitio.
  // `key` cambia en cada clic: repetir el enlace de la misma sección vuelve a bajar.
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView();
  }, [hash, key]);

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
