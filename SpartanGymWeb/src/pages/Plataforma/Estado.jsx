const CLASES = { ok: 'pf-ok', aviso: 'pf-tono-aviso', peligro: 'pf-peligro', acento: 'pf-acento', neutro: 'pf-neutro' };

/** Un estado: punto de color y palabra. */
const Estado = ({ etiqueta, tono }) => <span className={`pf-estado ${CLASES[tono]}`}>{etiqueta}</span>;

export default Estado;
