import { useEffect, useRef, useState } from 'react';
import { Pause, Play } from 'lucide-react';

const CON_VIDEO = '(min-width: 860px) and (prefers-reduced-motion: no-preference)';

/** Los videos que están en pantalla. Solo se mueve el primero; al salir, le toca al siguiente. */
const enPantalla = [];

const quitar = (video) => {
  const lugar = enPantalla.indexOf(video);
  if (lugar >= 0) enPantalla.splice(lugar, 1);
  video.pause();
  enPantalla[0]?.play().catch(() => {});
};

const poner = (video) => {
  if (!enPantalla.includes(video)) enPantalla.push(video);
  if (enPantalla[0] === video) video.play().catch(() => {});
};

/**
 * Fondo decorativo: una foto que pasa a video cuando la página ya cargó y el fondo está a la vista. En
 * celular, con ahorro de datos o si la persona pidió menos movimiento, se queda en foto y el video ni
 * se descarga. `alLlegar` deja también la foto para cuando la persona baja hasta ahí.
 */
const FondoVideo = ({ src, foto, fotoCelular, alLlegar = false }) => {
  const video = useRef(null);
  const [conVideo, setConVideo] = useState(false);
  const [listo, setListo] = useState(false);
  const [pausado, setPausado] = useState(false);

  useEffect(() => {
    if (!window.matchMedia || navigator.connection?.saveData) return undefined;
    const media = window.matchMedia(CON_VIDEO);
    const revisar = () => setConVideo(media.matches);
    if (document.readyState === 'complete') revisar();
    else window.addEventListener('load', revisar, { once: true });
    media.addEventListener('change', revisar);
    return () => {
      window.removeEventListener('load', revisar);
      media.removeEventListener('change', revisar);
    };
  }, []);

  // Fuera de la pantalla se detiene.
  useEffect(() => {
    const actual = video.current;
    if (!conVideo || pausado) return undefined;
    const observador = new IntersectionObserver(([entrada]) => (entrada.isIntersecting ? poner(actual) : quitar(actual)));
    observador.observe(actual);
    return () => {
      observador.disconnect();
      quitar(actual);
    };
  }, [conVideo, pausado]);

  return (
    <>
      <div className="pg-fondo" aria-hidden="true">
        <div className="pg-fondo-mueve">
        <picture>
          <source media="(max-width: 859px)" srcSet={fotoCelular} />
          <img src={foto} alt="" loading={alLlegar ? 'lazy' : 'eager'} fetchPriority={alLlegar ? 'auto' : 'high'} />
        </picture>
        {conVideo && (
          <video
            ref={video}
            src={src}
            muted
            loop
            playsInline
            preload="none"
            data-listo={listo}
            onPlaying={() => setListo(true)}
            onError={() => setConVideo(false)}
          />
        )}
        </div>
      </div>
      {conVideo && (
        <button type="button" className="pg-pausa" onClick={() => setPausado(!pausado)} aria-label={pausado ? 'Reproducir el video de fondo' : 'Pausar el video de fondo'}>
          {pausado ? <Play size={18} aria-hidden="true" /> : <Pause size={18} aria-hidden="true" />}
        </button>
      )}
    </>
  );
};

export default FondoVideo;
