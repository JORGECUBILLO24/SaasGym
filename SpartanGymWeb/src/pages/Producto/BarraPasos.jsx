import { useEffect, useRef, useState } from 'react';
import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';

const CENTRO = 115;
/** Cuánto se aplasta un círculo visto en tres cuartos. */
const GIRO = 0.27;
/** Un par de discos por cada paso, del que va pegado al tope hacia afuera: radio, grueso, color y kilos. */
const DISCOS = [
  { radio: 104, grueso: 32, color: 'azul', kilos: 20 },
  { radio: 88, grueso: 28, color: 'hierro', kilos: 15 },
  { radio: 70, grueso: 24, color: 'azul', kilos: 10 },
  { radio: 53, grueso: 20, color: 'hierro', kilos: 5 },
];
const TOPE_IZQUIERDO = 330;
const TOPE_DERECHO = 872;
const SEPARACION = 3;

/** Dónde empieza cada disco. Se mira desde la derecha: a los dos lados se ve la cara derecha. */
const colocar = (lado) => {
  let borde = lado === 'izquierdo' ? TOPE_IZQUIERDO : TOPE_DERECHO + 14;
  return DISCOS.map((disco, paso) => {
    const x = lado === 'izquierdo' ? borde - disco.grueso : borde;
    borde = lado === 'izquierdo' ? x - SEPARACION : x + disco.grueso + SEPARACION;
    return { ...disco, x, paso };
  });
};
// El que tapa va después: por la izquierda, de afuera hacia el tope; por la derecha, al revés.
const IZQUIERDOS = colocar('izquierdo').reverse();
const DERECHOS = colocar('derecho');
const PUNTA = DERECHOS.at(-1).x + DERECHOS.at(-1).grueso;

const Disco = ({ x, radio, grueso, color, kilos, paso, lado }) => {
  const ancho = radio * GIRO;
  const letras = `pg-letras-${lado}-${paso}`;
  const canto = (dentro) => `M${x + dentro} ${CENTRO - radio}A${ancho} ${radio} 0 0 0 ${x + dentro} ${CENTRO + radio}H${x + grueso - dentro}A${ancho} ${radio} 0 0 1 ${x + grueso - dentro} ${CENTRO - radio}Z`;
  return (
    <g className={`pg-disco pg-disco--${lado}`} style={{ '--paso': paso }}>
      <path d={canto(0)} fill={`url(#pg-canto-${color})`} />
      <path d={canto(grueso * 0.3)} fill="#fff" opacity=".07" />
      <g transform={`translate(${x + grueso} ${CENTRO}) scale(${GIRO} 1)`}>
        <circle r={radio} fill={`url(#pg-cara-${color})`} />
        <circle r={radio * 0.965} fill="none" stroke="#fff" strokeOpacity=".28" strokeWidth="1.5" />
        <circle r={radio * 0.9} fill="none" stroke="#000" strokeOpacity=".35" strokeWidth="2.5" />
        <g className="pg-disco-gira">
          <path id={letras} d={`M${-radio * 0.7} 0A${radio * 0.7} ${radio * 0.7} 0 1 1 ${radio * 0.7} 0A${radio * 0.7} ${radio * 0.7} 0 1 1 ${-radio * 0.7} 0`} fill="none" />
          <text fill="#fff" fillOpacity=".92" fontSize={radio * 0.2} fontWeight="800" letterSpacing={radio * 0.02}>
            <textPath href={`#${letras}`} startOffset="4%">{NOMBRE_PRODUCTO.toUpperCase()}</textPath>
            <textPath href={`#${letras}`} startOffset="58%">{kilos} KG</textPath>
          </text>
        </g>
        <circle r={radio * 0.52} fill="#000" fillOpacity=".22" />
        <circle r={radio * 0.5} fill={`url(#pg-cara-${color})`} />
        <circle r="25" fill="url(#pg-acero)" />
        <circle r="17" fill="#22282f" />
        <circle r={radio} fill="url(#pg-brillo)" />
      </g>
    </g>
  );
};

const Defs = () => (
  <defs>
    {/* El canto es un cilindro acostado: luz arriba y sombra abajo. */}
    <linearGradient id="pg-canto-azul" x2="0" y2="1">
      <stop offset="0" stopColor="#12386f" /><stop offset=".2" stopColor="#4b8bea" /><stop offset=".42" stopColor="#1f5cb8" /><stop offset="1" stopColor="#081a35" />
    </linearGradient>
    <linearGradient id="pg-canto-hierro" x2="0" y2="1">
      <stop offset="0" stopColor="#2b3138" /><stop offset=".2" stopColor="#8a94a0" /><stop offset=".42" stopColor="#4a525b" /><stop offset="1" stopColor="#14181c" />
    </linearGradient>
    <radialGradient id="pg-cara-azul" cx=".38" cy=".28" r=".85">
      <stop offset="0" stopColor="#3b7ddd" /><stop offset=".5" stopColor="#1f5cb8" /><stop offset="1" stopColor="#0e2f63" />
    </radialGradient>
    <radialGradient id="pg-cara-hierro" cx=".38" cy=".28" r=".85">
      <stop offset="0" stopColor="#6d7782" /><stop offset=".5" stopColor="#454d56" /><stop offset="1" stopColor="#23282e" />
    </radialGradient>
    <linearGradient id="pg-brillo" x2="1" y2="1">
      <stop offset=".12" stopColor="#fff" stopOpacity="0" /><stop offset=".3" stopColor="#fff" stopOpacity=".22" /><stop offset=".42" stopColor="#fff" stopOpacity="0" /><stop offset="1" stopColor="#000" stopOpacity=".2" />
    </linearGradient>
    <linearGradient id="pg-acero" x2="0" y2="1">
      <stop offset="0" stopColor="#6b7682" /><stop offset=".28" stopColor="#f3f6f9" /><stop offset=".55" stopColor="#a4afbb" /><stop offset="1" stopColor="#3e4751" />
    </linearGradient>
    <pattern id="pg-moleteado" width="5" height="5" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
      <path d="M0 0H5M0 0V5" stroke="#1c2228" strokeOpacity=".5" strokeWidth="1.4" />
    </pattern>
    <radialGradient id="pg-sombra"><stop offset="0" stopColor="#000" stopOpacity=".45" /><stop offset="1" stopColor="#000" stopOpacity="0" /></radialGradient>
  </defs>
);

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
    <svg ref={barra} className="pg-barra" data-cargada={cargada} viewBox="0 0 1200 250" aria-hidden="true" focusable="false">
      <Defs />
      {[265, 960].map((x) => <ellipse key={x} cx={x} cy="232" rx="170" ry="13" fill="url(#pg-sombra)" />)}
      <rect x="170" y={CENTRO - 13} width="170" height="26" rx="5" fill="url(#pg-acero)" />
      {IZQUIERDOS.map((disco) => <Disco key={disco.kilos} lado="izquierdo" {...disco} />)}
      <rect x={TOPE_IZQUIERDO} y={CENTRO - 8} width={TOPE_DERECHO - TOPE_IZQUIERDO} height="16" fill="url(#pg-acero)" />
      {[400, 662].map((x) => <rect key={x} x={x} y={CENTRO - 8} width="138" height="16" fill="url(#pg-moleteado)" />)}
      <rect x={TOPE_IZQUIERDO} y={CENTRO - 21} width="15" height="42" rx="5" fill="url(#pg-acero)" />
      <rect x={TOPE_DERECHO} y={CENTRO - 21} width="15" height="42" rx="5" fill="url(#pg-acero)" />
      <rect x={TOPE_DERECHO + 14} y={CENTRO - 13} width={PUNTA - TOPE_DERECHO} height="26" fill="url(#pg-acero)" />
      {DERECHOS.map((disco) => <Disco key={disco.kilos} lado="derecho" {...disco} />)}
      <path d={`M${PUNTA} ${CENTRO - 13}H1052V${CENTRO + 13}H${PUNTA}A3.5 13 0 0 1 ${PUNTA} ${CENTRO - 13}Z`} fill="url(#pg-acero)" />
      <ellipse cx="1052" cy={CENTRO} rx="3.8" ry="13" fill="#c3ccd6" />
    </svg>
  );
};

export default BarraPasos;
