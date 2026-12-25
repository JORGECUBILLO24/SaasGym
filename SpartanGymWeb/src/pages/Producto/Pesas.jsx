import credencial from '../../assets/pesas/credencial.webp';
import cronometro from '../../assets/pesas/cronometro.webp';
import disco from '../../assets/pesas/disco.webp';
import giro from '../../assets/pesas/mancuerna-giro.webp';
import giroCelular from '../../assets/pesas/mancuerna-giro-movil.webp';
import mancuerna from '../../assets/pesas/mancuerna.webp';
import monedas from '../../assets/pesas/monedas.webp';
import qr from '../../assets/pesas/qr.webp';
import rusa from '../../assets/pesas/rusa.webp';
import tarro from '../../assets/pesas/tarro.webp';
import termo from '../../assets/pesas/termo.webp';
import { CARGAS } from './contenido';

const PESAS = {
  disco: { src: disco, ancho: 640, alto: 790 },
  mancuerna: { src: mancuerna, ancho: 840, alto: 501 },
  rusa: { src: rusa, ancho: 480, alto: 712 },
  credencial: { src: credencial, ancho: 640, alto: 427 },
  cronometro: { src: cronometro, ancho: 500, alto: 633 },
  monedas: { src: monedas, ancho: 440, alto: 618 },
  qr: { src: qr, ancho: 560, alto: 589 },
  tarro: { src: tarro, ancho: 500, alto: 618 },
  termo: { src: termo, ancho: 400, alto: 654 },
};

/** Una pesa o un objeto suelto, de adorno. Al bajar se mueve a su propio ritmo: `lugar` dice dónde va y cuánto. */
export const Pesa = ({ tipo, lugar, i }) => {
  const { src, ancho, alto } = PESAS[tipo];
  return <img className={`pg-pesa pg-pesa--${lugar}`} style={i === undefined ? undefined : { '--i': i }} src={src} alt="" width={ancho} height={alto} loading="lazy" decoding="async" />;
};

/**
 * La mancuerna gira y las tareas se encienden una por una mientras se baja, cada una con su objeto. Es una sola imagen con 30
 * posiciones (5 × 6) que el CSS recorre con el desplazamiento. Sin soporte, o con menos movimiento, la
 * sección mide lo normal, la mancuerna queda quieta y las tareas se leen todas.
 */
const EscenaPeso = () => (
  <section className="pg-peso" data-puntero="" aria-labelledby="pg-peso">
    <div className="pg-peso-fijo">
      <div className="pg-peso-giro" aria-hidden="true">
        <picture>
          <source media="(max-width: 859px)" srcSet={giroCelular} />
          <img src={giro} alt="" width="3800" height="3510" loading="lazy" decoding="async" />
        </picture>
      </div>
      <div className="pg-orbita">
        {CARGAS.map(({ titulo, objeto }, i) => <Pesa key={titulo} tipo={objeto} lugar={`orbita-${i + 1}`} i={i} />)}
      </div>
      <Pesa tipo="disco" lugar="cerca" />
      <div className="pg-ancho">
        <h2 id="pg-peso">El peso lo carga el sistema<span className="pg-punto">.</span></h2>
        <p>Tú atiendes a tu gente.</p>
        <ul>
          {CARGAS.map(({ titulo, texto }, i) => (
            <li key={titulo} style={{ '--i': i }}><strong>{titulo}</strong> <span>{texto}</span></li>
          ))}
        </ul>
      </div>
    </div>
  </section>
);

export default EscenaPeso;
