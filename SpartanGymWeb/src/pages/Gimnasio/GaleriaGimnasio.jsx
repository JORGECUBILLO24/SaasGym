import { useEffect, useRef, useState } from 'react';
import { ArrowLeft, ArrowRight } from 'lucide-react';

const limitar = (indice, total) => Math.min(total - 1, Math.max(0, indice));

/**
 * Las fotos del gimnasio: una pestaña por foto y la foto en grande, que en el teléfono también se pasa
 * con el dedo. fotos: [{ nombre, imagen }]; sin imagen todavía, queda su lugar.
 */
const GaleriaGimnasio = ({ fotos }) => {
  const riel = useRef(null);
  const pestanas = useRef(null);
  // A dónde va el riel cuando lo mueve un botón: las fotos por las que pasa no cambian la pestaña.
  const destino = useRef(null);
  const [actual, setActual] = useState(0);
  const total = fotos.length;
  const elegida = limitar(actual, total);

  useEffect(() => {
    const contenedor = riel.current;
    if (!contenedor || !window.IntersectionObserver) return undefined;
    const observador = new IntersectionObserver((entradas) => {
      entradas.filter((entrada) => entrada.isIntersecting).forEach((entrada) => {
        const indice = Number(entrada.target.dataset.indice);
        if (destino.current !== null && destino.current !== indice) return;
        destino.current = null;
        setActual(indice);
      });
    }, { root: contenedor, threshold: 0.65 });
    [...contenedor.children].forEach((foto) => observador.observe(foto));
    return () => observador.disconnect();
  }, [total]);

  // En el teléfono no caben todas las pestañas: la elegida queda a la vista, sin mover la página.
  useEffect(() => {
    const lista = pestanas.current;
    const pestana = lista?.children[elegida];
    if (pestana) lista.scrollLeft = pestana.offsetLeft - (lista.clientWidth - pestana.offsetWidth) / 2;
  }, [elegida]);

  const irA = (indice) => {
    const nuevo = limitar(indice, total);
    if (nuevo === elegida) return;
    const foto = riel.current?.children[nuevo];
    destino.current = nuevo;
    setActual(nuevo);
    const quieto = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    riel.current?.scrollTo?.({ left: foto?.offsetLeft ?? 0, behavior: quieto ? 'instant' : 'smooth' });
  };

  const conTeclado = (evento) => {
    const a = { ArrowLeft: elegida - 1, ArrowRight: elegida + 1, Home: 0, End: total - 1 }[evento.key];
    if (a === undefined) return;
    evento.preventDefault();
    irA(a);
    pestanas.current?.children[limitar(a, total)]?.focus({ preventScroll: true });
  };
  const soltar = () => { destino.current = null; };

  return (
    <section className="gx-galeria" aria-labelledby="gx-galeria">
      <div className="gx-ancho">
        <h2 id="gx-galeria">Conoce el lugar</h2>
        {total > 1 && (
          <div ref={pestanas} role="tablist" aria-labelledby="gx-galeria" className="gx-pestanas" onKeyDown={conTeclado}>
            {fotos.map(({ nombre }, indice) => (
              <button key={indice} type="button" role="tab" id={`gx-pestana-${indice}`} aria-controls={`gx-foto-${indice}`}
                aria-selected={indice === elegida} tabIndex={indice === elegida ? 0 : -1} onClick={() => irA(indice)}>
                {nombre}
              </button>
            ))}
          </div>
        )}
        <div className="gx-marco">
          <div ref={riel} className="gx-riel" onPointerDown={soltar} onWheel={soltar}>
            {fotos.map(({ nombre, imagen }, indice) => (
              <div key={indice} id={`gx-foto-${indice}`} data-indice={indice} aria-hidden={indice !== elegida}
                role={total > 1 ? 'tabpanel' : undefined} aria-labelledby={total > 1 ? `gx-pestana-${indice}` : undefined}>
                {imagen && <img src={imagen} alt={nombre} />}
              </div>
            ))}
          </div>
          <div className="gx-marco-pie">
            <p>{fotos[elegida].nombre}</p>
            {total > 1 && (
              <div className="gx-mandos">
                <span>{elegida + 1} / {total}</span>
                <button type="button" aria-label="Foto anterior" disabled={elegida === 0} onClick={() => irA(elegida - 1)}><ArrowLeft size={18} aria-hidden="true" /></button>
                <button type="button" aria-label="Foto siguiente" disabled={elegida === total - 1} onClick={() => irA(elegida + 1)}><ArrowRight size={18} aria-hidden="true" /></button>
              </div>
            )}
          </div>
        </div>
      </div>
    </section>
  );
};

export default GaleriaGimnasio;
