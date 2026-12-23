import { useState } from 'react';
import { Link } from 'react-router-dom';
import { CalendarCheck, Dumbbell, QrCode } from 'lucide-react';
import PiePagina from '../../components/PiePagina';
import { obtenerNombreGimnasio } from '../../utils/configuracionApp';
import { obtenerContacto } from '../../utils/contacto';
import { obtenerLogosApp } from '../../utils/logosApp';
import { NOMBRE_PRODUCTO, enlacesLegales } from '../../utils/marcaProducto';
import { DESCRIPCION_DE_SIEMPRE, enlaceWhatsapp, tituloDeSiempre } from '../../utils/paginaGimnasio';
import GaleriaGimnasio from './GaleriaGimnasio';
import { INICIOS } from './InicioGimnasio';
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

/**
 * La página pública de un gimnasio, ya con sus datos. La usan /g/:slug y la vista previa del editor.
 *
 * @param datos lo que da /api/gimnasio-publico; `pagina` es null si el gimnasio no la ha editado
 * @param fotos lo que da /api/gimnasio-publico/fotos; null mientras llega
 */
const VistaGimnasio = ({ slug, configuracion, datos: { planes, horario, sucursales, pagina }, fotos }) => {
  const nombre = obtenerNombreGimnasio(configuracion);
  const { estilo = 'DISCO', titulo, descripcion, whatsapp, facebook, instagram, mapa, contacto = true, conFoto, galeria = [] } = pagina || {};
  const { principal, acceso } = obtenerLogosApp(configuracion);
  const { correo, telefono } = contacto ? obtenerContacto(configuracion) : {};
  const canales = { telefono, correo, whatsapp: enlaceWhatsapp(whatsapp), facebook, instagram };
  const hayContacto = Object.values(canales).some(Boolean);
  const gimnasio = `?gimnasio=${encodeURIComponent(slug)}`;
  const registro = `/registro${gimnasio}`;
  // Sin foto propia de la página, la que ya usaba: la del fondo de acceso.
  const foto = conFoto && !fotos ? null : (conFoto && fotos.principal) || configuracion.fondoLogin || '';
  const deGaleria = galeria.map((nombreFoto, indice) => ({ nombre: nombreFoto, imagen: fotos?.galeria[indice] }))
    .filter(({ imagen }) => imagen || !fotos);
  const Inicio = INICIOS[estilo] || INICIOS.DISCO;
  // En Recepción el horario y la primera sucursal ya van arriba.
  const arriba = estilo === 'RECEPCION';
  const horarioAbajo = arriba ? null : horario;
  const lugares = arriba && sucursales.length === 1 ? [] : sucursales;
  const mapaAbajo = arriba && sucursales.length > 0 ? '' : mapa;
  const hayLugares = lugares.length > 0 || Boolean(mapaAbajo);

  return (
    <div className="gx" data-estilo={estilo.toLowerCase()}>
      <a className="gx-saltar" href="#contenido">Saltar al contenido</a>
      <header className="gx-ancho gx-cabecera">
        <Marca logo={principal || acceso} nombre={nombre} />
        <Link to={`/login${gimnasio}`}>Acceso del personal</Link>
      </header>

      <main id="contenido" tabIndex={-1}>
        <Inicio
          nombre={nombre} titulo={titulo || tituloDeSiempre(nombre)} descripcion={descripcion || DESCRIPCION_DE_SIEMPRE} foto={foto}
          horario={horario} sucursales={sucursales} mapa={mapa} registro={registro} whatsapp={canales.whatsapp} hayContacto={hayContacto}
        />

        {planes.length > 0 && <Planes planes={planes} moneda={configuracion.currency} registro={registro} enFilas={estilo !== 'DISCO'} />}

        {deGaleria.length > 0 && <GaleriaGimnasio fotos={deGaleria} />}

        <ComoEmpezar />

        {(horarioAbajo || hayLugares || hayContacto) && (
          <div>
            <div className="gx-ancho gx-datos" data-horario={horarioAbajo ? '' : undefined}>
              {horarioAbajo && <Horario horario={horarioAbajo} />}
              {(hayLugares || hayContacto) && (
                <div className="gx-lado">
                  {hayLugares && <Sucursales sucursales={lugares} mapa={mapaAbajo} />}
                  {hayContacto && <Contacto {...canales} />}
                </div>
              )}
            </div>
          </div>
        )}

        <section aria-labelledby="gx-cuenta">
          <div className="gx-ancho">
            <h2 id="gx-cuenta">Con tu cuenta, en la app para Android</h2>
            <ul className="gx-cuenta">
              {CON_LA_CUENTA.map(({ icono: Icono, titulo: tituloCuenta, texto }) => (
                <li key={tituloCuenta}>
                  <Icono size={28} aria-hidden="true" />
                  <h3>{tituloCuenta}</h3>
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
          (telefono || correo) && { titulo: 'Contacto', ancha: true, enlaces: [telefono && [telefono, enlaceTelefono(telefono)], correo && [correo, `mailto:${correo}`]].filter(Boolean) },
          { titulo: 'Legal', enlaces: enlacesLegales() },
        ].filter(Boolean)}
        derechos={`© ${new Date().getFullYear()} ${nombre}`}
        cierre={<Link to="/">Hecho con {NOMBRE_PRODUCTO}</Link>}
      />
    </div>
  );
};

export default VistaGimnasio;
