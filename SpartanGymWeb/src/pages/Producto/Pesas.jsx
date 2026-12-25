import credencial from '../../assets/pesas/credencial.webp';
import cronometro from '../../assets/pesas/cronometro.webp';
import mancuerna from '../../assets/pesas/mancuerna.webp';
import monedas from '../../assets/pesas/monedas.webp';
import qr from '../../assets/pesas/qr.webp';
import tarro from '../../assets/pesas/tarro.webp';
import { CARGAS } from './contenido';

const PESAS = {
  mancuerna: { src: mancuerna, ancho: 840, alto: 501 },
  credencial: { src: credencial, ancho: 640, alto: 427 },
  cronometro: { src: cronometro, ancho: 500, alto: 633 },
  monedas: { src: monedas, ancho: 440, alto: 618 },
  qr: { src: qr, ancho: 560, alto: 589 },
  tarro: { src: tarro, ancho: 500, alto: 618 },
};

/**
 * La mancuerna o uno de sus objetos, de adorno. Es una imagen quieta y también la parada donde se detiene el
 * modelo en 3D (escena3d.js), que la reemplaza si el equipo puede. `lugar` dice dónde va.
 */
export const Pesa = ({ tipo, lugar }) => {
  const { src, ancho, alto } = PESAS[tipo];
  return <img className={`pg-pesa pg-pesa--${lugar}`} data-tipo={tipo} src={src} alt="" width={ancho} height={alto} loading="lazy" decoding="async" />;
};

/**
 * La sección se detiene mientras se baja y las tareas se encienden una por una, cada una con su objeto
 * alrededor de la mancuerna. Con menos movimiento mide lo normal y las tareas se leen todas.
 */
const EscenaPeso = () => (
  <section className="pg-peso" aria-labelledby="pg-peso">
    <div className="pg-peso-fijo">
      <Pesa tipo="mancuerna" lugar="peso" />
      <div className="pg-orbita">
        {CARGAS.map(({ titulo, objeto }, i) => <Pesa key={titulo} tipo={objeto} lugar={`orbita-${i + 1}`} />)}
      </div>
      <div className="pg-ancho">
        <h2 id="pg-peso">El peso lo carga el sistema.</h2>
        <p>Tú atiendes a tu gente.</p>
        <ul>
          {CARGAS.map(({ titulo, texto }) => <li key={titulo}><strong>{titulo}</strong> <span>{texto}</span></li>)}
        </ul>
      </div>
      <div className="pg-mango" aria-hidden="true" />
    </div>
  </section>
);

export default EscenaPeso;
