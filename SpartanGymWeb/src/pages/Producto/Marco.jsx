import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ArrowUp, ArrowUpRight, Menu, X } from 'lucide-react';
import PiePagina from '../../components/PiePagina';
import SimboloMarca from '../../components/SimboloMarca';
import { CONTACTO_PRODUCTO, LEMA_PRODUCTO, NOMBRE_PRODUCTO, enlacesLegales, mediosDeContacto } from '../../utils/marcaProducto';
import './producto.css';

const Marca = () => (
  <Link to="/" className="pg-marca" aria-label={`${NOMBRE_PRODUCTO}, inicio`}>
    <SimboloMarca />
    <span>{NOMBRE_PRODUCTO}</span>
  </Link>
);

/** Solo existe si hay a dónde escribir. */
export const BotonDemo = ({ contacto, className = '' }) => {
  const [medio] = mediosDeContacto(contacto);
  if (!medio) return null;
  return <a className={`pg-boton ${className}`} href={medio.demo}>Pedir una demo</a>;
};

const Pie = ({ contacto, planes, politicaReembolso }) => {
  const medios = mediosDeContacto(contacto);
  const enlaceDe = (tipo) => medios.find((medio) => medio.tipo === tipo)?.enlace;
  const columnas = [
    { titulo: 'Producto', enlaces: [['Cómo funciona', '/#funciones'], ['Cómo empezar', '/#como-empezar'], ...(planes.length ? [['Planes', '/#planes']] : []), ['App para Android', '/#app'], ['Iniciar sesión', '/login']] },
    { titulo: 'Funciones', enlaces: [['Socios y membresías', '/#socios'], ['Entrada con QR', '/#entrada'], ['Ventas e inventario', '/#ventas'], ['Rutinas', '/#app']] },
    // Sin contacto puesto no llevan a nada: se ven atenuados hasta que se escriba en la plataforma.
    { titulo: 'Soporte', enlaces: [['Preguntas frecuentes', '/#preguntas'], ['Contacto', medios.length > 0 && '/#contacto'], ['WhatsApp', enlaceDe('WhatsApp')], ['Correo', enlaceDe('Correo')]] },
    { titulo: 'Legal', enlaces: [...enlacesLegales(), ['Reembolsos', politicaReembolso && '/reembolsos']] },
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

const SECCIONES = [['Funciones', '/#funciones'], ['Cómo empezar', '/#como-empezar'], ['Planes', '/#planes'], ['Preguntas', '/#preguntas']];

/** Si la página ya bajó y qué sección se está leyendo: la que cruza la línea a un tercio de la pantalla. */
const useDesplazamiento = () => {
  const [estado, setEstado] = useState({ bajada: false, seccion: '' });
  const { pathname } = useLocation();

  useEffect(() => {
    const revisar = () => {
      const linea = window.innerHeight / 3;
      const actual = SECCIONES.find(([, destino]) => {
        const caja = document.getElementById(destino.slice(2))?.getBoundingClientRect();
        return caja && caja.top <= linea && caja.bottom > linea;
      });
      const nuevo = { bajada: window.scrollY > 24, seccion: actual?.[1] ?? '' };
      setEstado((previo) => (previo.bajada === nuevo.bajada && previo.seccion === nuevo.seccion ? previo : nuevo));
    };
    revisar();
    window.addEventListener('scroll', revisar, { passive: true });
    window.addEventListener('resize', revisar);
    return () => {
      window.removeEventListener('scroll', revisar);
      window.removeEventListener('resize', revisar);
    };
  }, [pathname]);

  return estado;
};

const SIN_PRODUCTO = { contacto: CONTACTO_PRODUCTO, planes: [], politicaReembolso: null };

/** Cabecera y pie de las páginas del producto: la portada y las legales. `producto` es lo que da useProducto. */
const Marco = ({ children, producto = SIN_PRODUCTO }) => {
  const { contacto, planes } = producto;
  const [menuAbierto, setMenuAbierto] = useState(false);
  const botonMenu = useRef(null);
  const { hash, key } = useLocation();
  const { bajada, seccion } = useDesplazamiento();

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
        data-bajada={bajada}
        onKeyDown={(evento) => {
          if (evento.key !== 'Escape' || !menuAbierto) return;
          setMenuAbierto(false);
          botonMenu.current?.focus();
        }}
      >
        <Marca />
        <nav id="pg-menu" aria-label="Secciones" data-abierto={menuAbierto}>
          {SECCIONES.filter(([, destino]) => destino !== '/#planes' || planes.length > 0).map(([texto, destino]) => (
            <Link key={texto} to={destino} aria-current={seccion === destino ? 'true' : undefined} onClick={() => setMenuAbierto(false)}>{texto}</Link>
          ))}
        </nav>
        <div className="pg-cabecera-acciones">
          <Link className="pg-entrar" to="/login">Iniciar sesión <ArrowUpRight size={16} aria-hidden="true" /></Link>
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
      <Pie {...producto} />
    </div>
  );
};

export default Marco;
