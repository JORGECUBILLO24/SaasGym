import { useEffect, useState } from 'react';
import { Link, useOutletContext } from 'react-router-dom';
import { CalendarCheck, Dumbbell, Mail, MapPin, Phone, QrCode } from 'lucide-react';
import PiePagina from '../../components/PiePagina';
import { sucursalesApi } from '../../services/api';
import { obtenerNombreGimnasio } from '../../utils/configuracionApp';
import { obtenerContacto } from '../../utils/contacto';
import { obtenerLogosApp } from '../../utils/logosApp';
import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';
import './portadaGimnasio.css';

// Lo que hace la app para cualquier socio. De cada gimnasio solo se dice lo que él configuró.
const CON_LA_CUENTA = [
  { icono: QrCode, titulo: 'Entras con tu teléfono', texto: 'Escaneas el código QR de recepción y listo.' },
  { icono: Dumbbell, titulo: 'Llevas tu rutina', texto: 'La que te asigne tu entrenador, con series, peso y descanso.' },
  { icono: CalendarCheck, titulo: 'Sabes cómo vas', texto: 'Tus asistencias y la fecha en que vence tu membresía.' },
];

const Marca = ({ logo, nombre }) => {
  const [fallido, setFallido] = useState('');
  return logo && fallido !== logo
    ? <img className="gx-logo" src={logo} alt={nombre} onError={() => setFallido(logo)} />
    : <span className="gx-nombre">{nombre}</span>;
};

/** Las sucursales son un extra: si no cargan, la página se muestra igual. */
const useSucursales = (slug) => {
  const [sucursales, setSucursales] = useState([]);
  useEffect(() => {
    let vigente = true;
    sucursalesApi.listarDisponibles(slug)
      .then((lista) => vigente && Array.isArray(lista) && setSucursales(lista))
      .catch(() => {});
    return () => { vigente = false; };
  }, [slug]);
  return sucursales;
};

const tamanoTitulo = (nombre) => (nombre.length > 45 ? 'largo' : nombre.length > 18 ? 'medio' : 'corto');

/** /g/:slug. PaginaGimnasio trae la marca; lo que el gimnasio no haya puesto, no aparece. */
const PortadaGimnasio = () => {
  const { slug, configuracion } = useOutletContext();
  const sucursales = useSucursales(slug);
  const nombre = obtenerNombreGimnasio(configuracion);
  const { principal, acceso } = obtenerLogosApp(configuracion);
  const { correo, telefono } = obtenerContacto(configuracion);
  const enlaceTelefono = `tel:${telefono.replace(/[^\d+]/g, '')}`;
  const hayContacto = Boolean(correo || telefono);
  const gimnasio = `?gimnasio=${encodeURIComponent(slug)}`;
  // Con una sola, su nombre no le dice nada a quien visita la página.
  const variasSucursales = sucursales.length > 1;

  return (
    <div className="gx">
      <a className="gx-saltar" href="#contenido">Saltar al contenido</a>
      <header className="gx-ancho gx-cabecera">
        <Marca logo={principal || acceso} nombre={nombre} />
        <Link to={`/login${gimnasio}`}>Acceso del personal</Link>
      </header>

      <main id="contenido" tabIndex={-1}>
        <section className="gx-inicio" data-foto={configuracion.fondoLogin ? '' : undefined}>
          <div className="gx-ancho">
            <div>
              <h1 data-largo={tamanoTitulo(nombre)}>Entrena en {nombre}</h1>
              <p>Crea tu cuenta de socio en línea. El plan lo activas en recepción.</p>
              <div className="gx-acciones">
                <Link className="gx-boton" to={`/registro${gimnasio}`}>Crear cuenta</Link>
                {hayContacto && <a className="gx-boton gx-boton--borde" href="#contacto">Contacto</a>}
              </div>
            </div>
          </div>
          {configuracion.fondoLogin && <img className="gx-foto" src={configuracion.fondoLogin} alt="" />}
        </section>

        <section className="gx-ancho gx-seccion" aria-labelledby="gx-cuenta">
          <h2 id="gx-cuenta">Con tu cuenta, en la app para Android</h2>
          <ul className="gx-cuenta">
            {CON_LA_CUENTA.map(({ icono: Icono, titulo, texto }) => (
              <li key={titulo}>
                <Icono size={28} aria-hidden="true" />
                <h3>{titulo}</h3>
                <p>{texto}</p>
              </li>
            ))}
          </ul>
        </section>

        {(variasSucursales || hayContacto) && (
          <div className="gx-datos">
            <div className="gx-ancho">
              {variasSucursales && (
                <section aria-labelledby="gx-sucursales">
                  <h2 id="gx-sucursales">Sucursales</h2>
                  <ul>
                    {sucursales.map((s) => <li key={s.id}><MapPin size={20} aria-hidden="true" /> <span>{s.nombre}</span></li>)}
                  </ul>
                </section>
              )}
              {hayContacto && (
                <section id="contacto" aria-labelledby="gx-contacto">
                  <h2 id="gx-contacto">Contacto</h2>
                  <ul>
                    {telefono && <li><Phone size={20} aria-hidden="true" /> <a href={enlaceTelefono}>{telefono}</a></li>}
                    {correo && <li><Mail size={20} aria-hidden="true" /> <a href={`mailto:${correo}`}>{correo}</a></li>}
                  </ul>
                </section>
              )}
            </div>
          </div>
        )}
      </main>

      <PiePagina
        marca={<p className="pie-nombre">{nombre}</p>}
        columnas={[
          { titulo: 'Cuenta', enlaces: [['Crear cuenta', `/registro${gimnasio}`], ['Acceso del personal', `/login${gimnasio}`]] },
          hayContacto && { titulo: 'Contacto', ancha: true, enlaces: [telefono && [telefono, enlaceTelefono], correo && [correo, `mailto:${correo}`]].filter(Boolean) },
          { titulo: 'Legal', enlaces: [['Privacidad', '/privacidad'], ['Términos', '/terminos'], ['Cookies', '/cookies']] },
        ].filter(Boolean)}
        derechos={`© ${new Date().getFullYear()} ${nombre}`}
        cierre={<Link to="/">Hecho con {NOMBRE_PRODUCTO}</Link>}
      />
    </div>
  );
};

export default PortadaGimnasio;
