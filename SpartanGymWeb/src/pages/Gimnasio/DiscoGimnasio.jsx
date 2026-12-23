const RADIO_LETRAS = 153;
const VUELTA = 2 * Math.PI * RADIO_LETRAS;

/**
 * Un disco de pesas con el nombre del gimnasio en el borde, para el inicio de quien no puso foto.
 * El nombre se repite hasta dar la vuelta; uno largo va una sola vez y con letra más chica.
 */
const DiscoGimnasio = ({ nombre }) => {
  const tramo = `${nombre.toUpperCase()}\u00a0●\u00a0`;
  const veces = Math.max(1, Math.floor(VUELTA / (tramo.length * 27)));
  const letra = Math.min(38, VUELTA / (tramo.length * veces * 0.74));

  return (
    <svg className="gx-disco" viewBox="0 0 400 400" aria-hidden="true" focusable="false">
      <defs>
        <path id="gx-borde" d={`M200 ${200 - RADIO_LETRAS}a${RADIO_LETRAS} ${RADIO_LETRAS} 0 1 1-.01 0`} />
      </defs>
      <circle className="gx-disco-goma" cx="200" cy="200" r="199" />
      <circle className="gx-disco-canto" cx="200" cy="200" r="191" />
      <text className="gx-disco-letras" fontSize={letra} dominantBaseline="central">
        <textPath href="#gx-borde" textLength={VUELTA * 0.995}>{tramo.repeat(veces)}</textPath>
      </text>
      <circle className="gx-disco-fondo" cx="200" cy="200" r="118" />
      <circle className="gx-disco-aro" cx="200" cy="200" r="100" />
      <circle className="gx-disco-buje" cx="200" cy="200" r="36" />
      <circle className="gx-disco-hueco" cx="200" cy="200" r="22" />
    </svg>
  );
};

export default DiscoGimnasio;
