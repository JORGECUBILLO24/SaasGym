import { useState } from 'react';
import { Link } from 'react-router-dom';
import { MapPin, MessageCircle } from 'lucide-react';
import { FOTOS } from '../../utils/fotosGimnasio';
import DiscoGimnasio from './DiscoGimnasio';
import { EnlaceMapa, EstadoAhora, SemanaHorario } from './SeccionesGimnasio';
import { plural } from '../../utils/textos';

// Lo primero que se ve de la página, en cada uno de los tres estilos.

/** Según lo que ocupa el nombre; «Entrena en » cabe siempre. */
const tamanoTitulo = (titulo) => {
  const largo = titulo.length - 'Entrena en '.length;
  return largo > 45 ? 'largo' : largo > 18 ? 'medio' : 'corto';
};

/** En los estilos de letra grande, una palabra muy larga también pide achicarla: si no, se partiría. */
const tamanoGrande = (titulo) => (titulo.split(/\s+/).some((palabra) => palabra.length > 12) ? 'largo' : tamanoTitulo(titulo));

const Acciones = ({ registro, whatsapp, hayContacto }) => (
  <div className="gx-acciones">
    <Link className="gx-boton" to={registro}>Crear cuenta</Link>
    {whatsapp
      ? <a className="gx-boton gx-boton--borde" href={whatsapp} target="_blank" rel="noreferrer"><MessageCircle size={20} aria-hidden="true" />WhatsApp</a>
      : hayContacto && <a className="gx-boton gx-boton--borde" href="#contacto">Contacto</a>}
  </div>
);

/** Una foto que ya no carga deja lugar a lo que habría sin ella. */
const useFoto = (foto) => {
  const [fallida, setFallida] = useState('');
  return [foto !== fallida && foto, () => setFallida(foto)];
};

/** foto: la dirección, '' si no hay, o null si todavía viene en camino. */
const InicioDisco = ({ nombre, titulo, descripcion, foto: fotoPedida, ...acciones }) => {
  const [foto, alFallar] = useFoto(fotoPedida);
  return (
    <section className="gx-inicio" data-foto={foto ? '' : undefined}>
      <div className="gx-ancho">
        <div>
          <h1 data-largo={tamanoTitulo(titulo)}>{titulo}</h1>
          <p>{descripcion}</p>
          <Acciones {...acciones} />
        </div>
      </div>
      {foto && <img className="gx-foto" src={foto} alt="" onError={alFallar} />}
      {foto === null && <div className="gx-foto" />}
      {foto === false || foto === '' || foto === undefined ? <DiscoGimnasio nombre={nombre} /> : null}
    </section>
  );
};

const InicioFoto = ({ titulo, descripcion, foto: fotoPedida, horario, sucursales, ...acciones }) => {
  const [propia, alFallar] = useFoto(fotoPedida);
  const lugar = sucursales.length > 1 ? plural(sucursales.length, 'sucursal', 'sucursales') : sucursales[0]?.direccion;
  return (
    <section className="gx-cartel">
      <div className="gx-cartel-foto">
        {propia && <img src={propia} alt="" onError={alFallar} />}
        {!propia && propia !== null && <img src={FOTOS.sentadilla.src} alt="" data-nuestra="" />}
        <div className="gx-ancho">
          <h1 data-largo={tamanoGrande(titulo)}>{titulo}</h1>
          <div className="gx-cartel-pie">
            <p>{descripcion}</p>
            <Acciones {...acciones} />
          </div>
        </div>
      </div>
      {(horario || lugar) && (
        <div className="gx-hoy">
          <div className="gx-ancho">
            {horario && <EstadoAhora horario={horario} />}
            {lugar && <p><MapPin size={20} aria-hidden="true" />{lugar}</p>}
          </div>
        </div>
      )}
    </section>
  );
};

const InicioRecepcion = ({ titulo, descripcion, horario, sucursales, mapa, ...acciones }) => {
  const sede = sucursales[0];
  return (
    <section className="gx-recibidor">
      <div className="gx-ancho" data-tablero={horario || sede ? '' : undefined}>
        <div>
          <h1 data-largo={tamanoGrande(titulo)}>{titulo}</h1>
          <p>{descripcion}</p>
          <Acciones {...acciones} />
        </div>
        {(horario || sede) && (
          <div className="gx-tablero">
            {horario && <><h2 className="sr-only">Horario</h2><EstadoAhora horario={horario} /><SemanaHorario horario={horario} /></>}
            {sede && (
              <div className="gx-lugar">
                <MapPin size={20} aria-hidden="true" />
                <span>{sede.direccion || sede.nombre}</span>
                {mapa && <EnlaceMapa mapa={mapa} />}
              </div>
            )}
          </div>
        )}
      </div>
    </section>
  );
};

export const INICIOS = { DISCO: InicioDisco, FOTO: InicioFoto, RECEPCION: InicioRecepcion };
