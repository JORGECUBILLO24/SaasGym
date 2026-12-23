import { Link } from 'react-router-dom';
import { Mail, MapPin, MessageCircle, Phone } from 'lucide-react';
import { IconoFacebook, IconoInstagram } from '../../components/IconosRedes';
import { formatearMoneda } from '../../utils/configuracionApp';
import { obtenerContacto } from '../../utils/contacto';
import { DIAS_SEMANA, a12 } from '../../utils/horario';
import { plural } from '../../utils/textos';

export const enlaceTelefono = (telefono) => `tel:${telefono.replace(/[^\d+]/g, '')}`;

/** En tarjetas o, con `enFilas`, uno debajo del otro. */
export const Planes = ({ planes, moneda, registro, enFilas = false }) => (
  <section aria-labelledby="gx-planes">
    <div className="gx-ancho">
      <h2 id="gx-planes">Planes</h2>
      <p className="gx-bajada">Crea tu cuenta y elige tu plan en recepción.</p>
      <ul className={enFilas ? 'gx-filas' : 'gx-planes'}>
        {planes.map(({ nombre, precio, duracionDias }, indice) => (
          <li key={nombre}>
            <h3 id={`gx-plan-${indice}`}>{nombre}</h3>
            <p className="gx-precio">{formatearMoneda(precio, moneda)}</p>
            <p>{plural(duracionDias, 'día', 'días')}</p>
            <Link className="gx-boton gx-boton--color" to={registro} aria-describedby={`gx-plan-${indice}`}>Crear cuenta</Link>
          </li>
        ))}
      </ul>
    </div>
  </section>
);

const PASOS = [
  { titulo: 'Crea tu cuenta', texto: 'En línea, con tu correo.' },
  { titulo: 'Activa tu plan en recepción', texto: 'Ahí lo eliges y lo pagas.' },
  { titulo: 'Entra con el QR', texto: 'Escanea con la app el código de recepción.' },
];

export const ComoEmpezar = () => (
  <section aria-labelledby="gx-empezar">
    <div className="gx-ancho">
      <h2 id="gx-empezar">Cómo empezar</h2>
      <ol className="gx-pasos">
        {PASOS.map(({ titulo, texto }) => (
          <li key={titulo}>
            <h3>{titulo}</h3>
            <p>{texto}</p>
          </li>
        ))}
      </ol>
    </div>
  </section>
);

const textoDelDia = ({ estado, apertura, cierre }) => {
  if (estado === 'ABIERTO') return `${a12(apertura)} a ${a12(cierre)}`;
  return estado === 'CERRADO' ? 'Cerrado' : 'Sin horario';
};

/** «Hoy» y «abierto» los dice la API, en la hora de Nicaragua: el teléfono puede tener otra. */
export const EstadoAhora = ({ horario: { hoy, abierto, semana } }) => (
  <p className="gx-estado" data-abierto={abierto ? '' : undefined}>
    {abierto ? `Abierto ahora, hasta las ${a12(semana.find(({ fecha }) => fecha === hoy).cierre)}` : 'Cerrado ahora'}
  </p>
);

export const SemanaHorario = ({ horario: { hoy, semana } }) => (
  <ul className="gx-horario">
    {semana.map((dia, indice) => (
      <li key={dia.fecha} aria-current={dia.fecha === hoy ? 'date' : undefined}>
        <span>{DIAS_SEMANA[indice].largo}{dia.fecha === hoy && <b>Hoy</b>}</span>
        <span>{textoDelDia(dia)}</span>
      </li>
    ))}
  </ul>
);

export const Horario = ({ horario }) => (
  <section aria-labelledby="gx-horario">
    <h2 id="gx-horario">Horario</h2>
    <EstadoAhora horario={horario} />
    <SemanaHorario horario={horario} />
    <p className="gx-nota">Hora de Nicaragua.</p>
  </section>
);

export const EnlaceMapa = ({ mapa }) => <a href={mapa} target="_blank" rel="noreferrer">Ver en el mapa</a>;

export const Sucursales = ({ sucursales, mapa }) => {
  // Con una sola, su nombre no le dice nada a quien visita la página.
  const varias = sucursales.length > 1;
  return (
    <section aria-labelledby="gx-sucursales">
      <h2 id="gx-sucursales">{varias ? 'Sucursales' : 'Dónde estamos'}</h2>
      <ul className="gx-lista">
        {sucursales.map(({ nombre, direccion, telefono }) => {
          const numero = obtenerContacto({ phone: telefono }).telefono;
          return (
            <li key={`${nombre}-${direccion}`}>
              <MapPin size={20} aria-hidden="true" />
              <div>
                {varias && <h3>{nombre}</h3>}
                {direccion && <p>{direccion}</p>}
                {numero && <a href={enlaceTelefono(numero)}>{numero}</a>}
              </div>
            </li>
          );
        })}
        {mapa && <li><MapPin size={20} aria-hidden="true" /> <EnlaceMapa mapa={mapa} /></li>}
      </ul>
    </section>
  );
};

const Red = ({ icono: Icono, href, children }) => (
  <li><Icono size={20} aria-hidden="true" /> <a href={href} target="_blank" rel="noreferrer">{children}</a></li>
);

/** Teléfono y correo son los de la configuración; el resto, lo que puso en su página. */
export const Contacto = ({ telefono, correo, whatsapp, facebook, instagram }) => (
  <section id="contacto" aria-labelledby="gx-contacto">
    <h2 id="gx-contacto">Contacto</h2>
    <ul className="gx-lista">
      {telefono && <li><Phone size={20} aria-hidden="true" /> <a href={enlaceTelefono(telefono)}>{telefono}</a></li>}
      {correo && <li><Mail size={20} aria-hidden="true" /> <a href={`mailto:${correo}`}>{correo}</a></li>}
      {whatsapp && <Red icono={MessageCircle} href={whatsapp}>WhatsApp</Red>}
      {facebook && <Red icono={IconoFacebook} href={facebook}>Facebook</Red>}
      {instagram && <Red icono={IconoInstagram} href={instagram}>Instagram</Red>}
    </ul>
  </section>
);
