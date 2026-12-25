import { Link } from 'react-router-dom';
import { ArrowDown, Plus } from 'lucide-react';
import { FOTOS } from '../../utils/fotosGimnasio';
import { LEMA_PRODUCTO, NOMBRE_PRODUCTO, mediosDeContacto } from '../../utils/marcaProducto';
import { CAPTURA_INICIO, FUNCIONES, PASOS, PREGUNTAS, PROBLEMAS } from './contenido';
import Marco, { BotonDemo } from './Marco';
import PlanesProducto from './PlanesProducto';
import useMovimiento from './useMovimiento';
import useObjetos3d from './useObjetos3d';
import usePuntero from './usePuntero';
import BarraPasos from './BarraPasos';
import EscenaPeso, { Pesa } from './Pesas';
import FondoVideo from './FondoVideo';
import { useProducto } from '../../utils/useProducto';
import videoFranja from '../../assets/gimnasio/franja.mp4';
import fotoFranja from '../../assets/gimnasio/franja.webp';
import fotoFranjaCelular from '../../assets/gimnasio/franja-movil.webp';
import videoInicio from '../../assets/gimnasio/inicio.mp4';
import fotoInicio from '../../assets/gimnasio/inicio.webp';
import fotoInicioCelular from '../../assets/gimnasio/inicio-movil.webp';

/** Las dos versiones de cada captura; el CSS deja a la vista solo la del tema en uso. */
const Captura = ({ captura, prioridad = false }) => ['claro', 'oscuro'].map((tema) => (
  <img
    key={tema}
    className={`pg-captura pg-solo-${tema}`}
    src={captura[tema]}
    alt={captura.alt}
    width={captura.ancho}
    height={captura.alto}
    loading={prioridad ? 'eager' : 'lazy'}
    decoding="async"
  />
));

/**
 * El teléfono con la app en uso: al bajar, un toque pasa de una pantalla a la siguiente hasta llegar a la
 * captura. Sin soporte, o con menos movimiento, se ve solo la captura.
 */
const Telefono = ({ captura, pantallas }) => (
  <div className="pg-telefono">
    <div className="pg-pantallas">
      <Captura captura={captura} />
      {pantallas.map((pantalla, i) => (
        <div key={pantalla} className={`pg-pantalla pg-pantalla--${i + 1}`} aria-hidden="true">
          <img src={pantalla} alt="" width="540" height="1170" loading="lazy" decoding="async" />
          <span className="pg-toque" />
        </div>
      ))}
    </div>
  </div>
);

const Portada = () => {
  const producto = useProducto();
  const { contacto, planes, politicaReembolso } = producto;
  const medios = mediosDeContacto(contacto);
  useMovimiento();
  useObjetos3d();
  usePuntero();

  return (
    <Marco producto={producto}>
      <section className="pg-inicio" data-puntero="" aria-labelledby="pg-titulo">
        <FondoVideo src={videoInicio} foto={fotoInicio} fotoCelular={fotoInicioCelular} />
        <div className="pg-ancho">
          <div className="pg-inicio-texto">
            <h1 id="pg-titulo">Mira quién entra, quién debe y qué te falta.</h1>
            <p>
              {NOMBRE_PRODUCTO} es para dueños de gimnasios de Nicaragua que quieren dejar el cuaderno.
              Socios, cobros, entrada, inventario y rutinas quedan en un mismo lugar.
            </p>
            <div className="pg-acciones">
              <BotonDemo contacto={contacto} />
              <Link className={`pg-boton ${medios.length ? 'pg-boton--borde' : ''}`} to="/#funciones">Ver funciones <ArrowDown size={18} aria-hidden="true" /></Link>
              <Link className="pg-boton pg-boton--borde" to="/#como-empezar">Cómo empezar</Link>
            </div>
          </div>
          <figure>
            <Pesa tipo="mancuerna" lugar="inicio" />
            <Captura captura={CAPTURA_INICIO} prioridad />
            <Pesa tipo="credencial" lugar="inicio-socio" />
            <Pesa tipo="monedas" lugar="inicio-cobro" />
            <Pesa tipo="qr" lugar="inicio-qr" />
            <figcaption>Inicio del administrador, con datos de ejemplo.</figcaption>
          </figure>
        </div>
      </section>

      <EscenaPeso />

      <section className="pg-banda pg-con-pesa" aria-labelledby="pg-problemas">
        <Pesa tipo="mancuerna" lugar="cambios" />
        <div className="pg-ancho">
          <h2 id="pg-problemas">Lo que cambia en tu día.</h2>
          <div className="pg-cambios" role="table" aria-label="Antes y después">
            <div role="row" className="pg-cambios-titulos">
              <span role="columnheader">Sin sistema</span>
              <span role="columnheader">Con {NOMBRE_PRODUCTO}</span>
            </div>
            {PROBLEMAS.map(({ hoy, con }) => (
              <div role="row" key={hoy}>
                <p role="cell">{hoy}</p>
                <p role="cell">{con}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      <div className="pg-franja">
        <FondoVideo src={videoFranja} foto={fotoFranja} fotoCelular={fotoFranjaCelular} alLlegar />
        <div className="pg-ancho"><p>{LEMA_PRODUCTO}</p></div>
      </div>

      <section id="funciones" className="pg-ancho pg-funciones pg-con-pesa" aria-labelledby="pg-funciones">
        <Pesa tipo="mancuerna" lugar="funciones" />
        <h2 id="pg-funciones">Lo que ya hace.</h2>
        {FUNCIONES.map(({ id, titulo, texto, puntos, captura, foto, pantallas, objetos }) => (
          <article key={id} id={id} className={pantallas ? 'pg-funcion pg-app' : 'pg-funcion'}>
            <div className="pg-funcion-texto">
              <h3>{titulo}</h3>
              <p>{texto}</p>
              <ul>{puntos.map((punto) => <li key={punto}>{punto}</li>)}</ul>
            </div>
            <div className="pg-carril">
              <figure className="pg-escena">
                <img className="pg-escena-foto" src={foto} alt="" loading="lazy" decoding="async" />
                {pantallas ? <Telefono captura={captura} pantallas={pantallas} /> : <Captura captura={captura} />}
                {objetos.map((objeto, i) => <Pesa key={objeto} tipo={objeto} lugar={`funcion-${i + 1}`} />)}
              </figure>
            </div>
          </article>
        ))}
        <p className="pg-nota">Las capturas son del sistema, con datos de ejemplo.</p>
      </section>

      <section id="como-empezar" className="pg-banda" aria-labelledby="pg-pasos">
        <div className="pg-ancho">
          <h2 id="pg-pasos">Cómo se empieza.</h2>
          <BarraPasos />
          <ol className="pg-pasos">
            {PASOS.map(({ titulo, texto }) => (
              <li key={titulo}>
                <h3>{titulo}</h3>
                <p>{texto}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {planes.length > 0 && <PlanesProducto planes={planes} contacto={contacto} politica={politicaReembolso} />}

      <section id="preguntas" className="pg-ancho pg-preguntas pg-con-pesa" aria-labelledby="pg-preguntas">
        <Pesa tipo="mancuerna" lugar="preguntas" />
        <h2 id="pg-preguntas">Preguntas frecuentes.</h2>
        <div>
          {PREGUNTAS.map(({ pregunta, respuesta }) => (
            <details key={pregunta}>
              <summary>{pregunta}<Plus size={20} aria-hidden="true" /></summary>
              <p>{respuesta}</p>
            </details>
          ))}
        </div>
      </section>

      <section id={medios.length ? 'contacto' : undefined} className="pg-cierre" data-puntero="" aria-labelledby="pg-cierre">
        <img src={FOTOS.sentadilla.src} alt="" loading="lazy" decoding="async" />
        <span className="pg-reunion">
          {['mancuerna', 'credencial', 'tarro', 'qr', 'monedas', 'cronometro'].map((tipo, i) => <Pesa key={tipo} tipo={tipo} lugar={`cierre-${i + 1}`} />)}
        </span>
        <div className="pg-ancho">
          {medios.length > 0 ? (
            <>
              <div>
                <h2 id="pg-cierre">Míralo con los datos de tu gimnasio.</h2>
                <p>Escríbenos y te mostramos cómo quedaría.</p>
                <ul>
                  {medios.map(({ tipo, texto, enlace }) => <li key={tipo}>{tipo}: <a href={enlace}>{texto}</a></li>)}
                </ul>
              </div>
              <BotonDemo contacto={contacto} />
            </>
          ) : (
            <>
              <div>
                <h2 id="pg-cierre">¿Tu gimnasio ya usa {NOMBRE_PRODUCTO}?</h2>
                <p>Entra con el correo y la contraseña de tu cuenta.</p>
              </div>
              <Link className="pg-boton" to="/login">Iniciar sesión</Link>
            </>
          )}
        </div>
      </section>
    </Marco>
  );
};

export default Portada;
