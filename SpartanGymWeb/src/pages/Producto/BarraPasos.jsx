import { useEffect, useRef, useState } from 'react';

/** Un par de discos por cada paso, del que va pegado al tope hacia afuera: [distancia, ancho, alto]. */
const DISCOS = [[0, 30, 156], [36, 26, 132], [68, 22, 104], [96, 18, 78]];
const TOPE_IZQUIERDO = 340;
const TOPE_DERECHO = 860;

/**
 * La barra se carga una sola vez, al llegar a ella: un par de discos por paso. Sin soporte o con menos
 * movimiento sale ya cargada.
 */
const BarraPasos = () => {
  const barra = useRef(null);
  const [cargada, setCargada] = useState(true);

  useEffect(() => {
    if (!('IntersectionObserver' in window) || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return undefined;
    const observador = new IntersectionObserver(([entrada]) => {
      setCargada(entrada.isIntersecting);
      if (entrada.isIntersecting) observador.disconnect();
    }, { threshold: 1 });
    observador.observe(barra.current);
    return () => observador.disconnect();
  }, []);

  return (
    <svg ref={barra} className="pg-barra" data-cargada={cargada} viewBox="0 0 1200 160" aria-hidden="true" focusable="false">
      <rect x={TOPE_IZQUIERDO} y="75" width={TOPE_DERECHO - TOPE_IZQUIERDO} height="10" fill="var(--pg-barra-metal)" />
      {[180, TOPE_DERECHO].map((x) => <rect key={x} x={x} y="70" width="160" height="20" rx="4" fill="var(--pg-barra-metal)" />)}
      {[TOPE_IZQUIERDO - 6, TOPE_DERECHO - 6].map((x) => <rect key={x} x={x} y="60" width="12" height="40" rx="3" fill="var(--pg-barra-tope)" />)}
      {DISCOS.map(([distancia, ancho, alto], paso) => (
        <g key={distancia} style={{ '--paso': paso }}>
          <rect className="pg-disco" x={TOPE_IZQUIERDO - 10 - distancia - ancho} y={80 - alto / 2} width={ancho} height={alto} rx="6" />
          <rect className="pg-disco pg-disco--derecho" x={TOPE_DERECHO + 10 + distancia} y={80 - alto / 2} width={ancho} height={alto} rx="6" />
        </g>
      ))}
    </svg>
  );
};

export default BarraPasos;
