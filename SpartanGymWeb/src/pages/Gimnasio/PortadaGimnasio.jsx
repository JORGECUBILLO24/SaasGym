import { useEffect, useState } from 'react';
import { Link, useOutletContext } from 'react-router-dom';
import { CalendarCheck, Dumbbell, QrCode } from 'lucide-react';
import PiePagina from '../../components/PiePagina';
import { gimnasioPublicoApi } from '../../services/api';
import { obtenerNombreGimnasio } from '../../utils/configuracionApp';
import { obtenerContacto } from '../../utils/contacto';
import { obtenerLogosApp } from '../../utils/logosApp';
import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';
import DiscoGimnasio from './DiscoGimnasio';
import { ComoEmpezar, Contacto, Horario, Planes, Sucursales, enlaceTelefono } from './SeccionesGimnasio';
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

const SIN_DATOS = { planes: [], horario: null, sucursales: [] };

/** Planes, horario y sucursales son un extra: si no cargan, la página se muestra igual. */
const useDatosPublicos = (slug) => {
  const [datos, setDatos] = useState(SIN_DATOS);
  useEffect(() => {
    let vigente = true;
    gimnasioPublicoApi.obtenerDe(slug)
      .then((recibidos) => vigente && setDatos({ ...SIN_DATOS, ...recibidos }))
      .catch(() => {});
    return () => { vigente = false; };
  }, [slug]);
  return datos;
};

const tamanoTitulo = (nombre) => (nombre.length > 45 ? 'largo' : nombre.length > 18 ? 'medio' : 'corto');

/** /g/:slug. PaginaGimnasio trae la marca; lo que el gimnasio no haya puesto, no aparece. */
const PortadaGimnasio = () => {
  const { slug, configuracion } = useOutletContext();
  const { planes, horario, sucursales } = useDatosPublicos(slug);
  const nombre = obtenerNombreGimnasio(configuracion);
  const [fotoFallida, setFotoFallida] = useState('');
  const foto = configuracion.fondoLogin !== fotoFallida && configuracion.fondoLogin;
  const { principal, acceso } = obtenerLogosApp(configuracion);
  const { correo, telefono } = obtenerContacto(configuracion);
  const hayContacto = Boolean(correo || telefono);
  const gimnasio = `?gimnasio=${encodeURIComponent(slug)}`;
  const registro = `/registro${gimnasio}`;
  const hayLado = sucursales.length > 0 || hayContacto;

  return (
    <div className="gx">
      <a className="gx-saltar" href="#contenido">Saltar al contenido</a>
      <header className="gx-ancho gx-cabecera">
        <Marca logo={principal || acceso} nombre={nombre} />
        <Link to={`/login${gimnasio}`}>Acceso del personal</Link>
      </header>

      <main id="contenido" tabIndex={-1}>
        <section className="gx-inicio" data-foto={foto ? '' : undefined}>
          <div className="gx-ancho">
            <div>
              <h1 data-largo={tamanoTitulo(nombre)}>Entrena en {nombre}</h1>
              <p>Crea tu cuenta de socio en línea. El plan lo activas en recepción.</p>
              <div className="gx-acciones">
                <Link className="gx-boton" to={registro}>Crear cuenta</Link>
                {hayContacto && <a className="gx-boton gx-boton--borde" href="#contacto">Contacto</a>}
              </div>
            </div>
          </div>
          {foto
            ? <img className="gx-foto" src={foto} alt="" onError={() => setFotoFallida(foto)} />
            : <DiscoGimnasio nombre={nombre} />}
        </section>

        {planes.length > 0 && <Planes planes={planes} moneda={configuracion.currency} registro={registro} />}

        <ComoEmpezar />

        {(horario || hayLado) && (
          <div>
            <div className="gx-ancho gx-datos" data-horario={horario ? '' : undefined}>
              {horario && <Horario horario={horario} />}
              {hayLado && (
                <div className="gx-lado">
                  {sucursales.length > 0 && <Sucursales sucursales={sucursales} />}
                  {hayContacto && <Contacto telefono={telefono} correo={correo} />}
                </div>
              )}
            </div>
          </div>
        )}

        <section aria-labelledby="gx-cuenta">
          <div className="gx-ancho">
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
          </div>
        </section>
      </main>

      <PiePagina
        marca={<p className="pie-nombre">{nombre}</p>}
        columnas={[
          { titulo: 'Cuenta', enlaces: [['Crear cuenta', registro], ['Acceso del personal', `/login${gimnasio}`]] },
          hayContacto && { titulo: 'Contacto', ancha: true, enlaces: [telefono && [telefono, enlaceTelefono(telefono)], correo && [correo, `mailto:${correo}`]].filter(Boolean) },
          { titulo: 'Legal', enlaces: [['Privacidad', '/privacidad'], ['Términos y condiciones', '/terminos'], ['Cookies', '/cookies']] },
        ].filter(Boolean)}
        derechos={`© ${new Date().getFullYear()} ${nombre}`}
        cierre={<Link to="/">Hecho con {NOMBRE_PRODUCTO}</Link>}
      />
    </div>
  );
};

export default PortadaGimnasio;
