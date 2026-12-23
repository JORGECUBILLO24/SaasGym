/** El símbolo de SaasGym: el mismo dibujo que docs/marca/saasgym-simbolo.svg. No lleva letras: si cambia el nombre, sigue sirviendo. */
const SimboloMarca = ({ medida = 32 }) => (
  <svg viewBox="0 0 32 32" width={medida} height={medida} aria-hidden="true">
    <rect width="32" height="32" rx="7" fill="#1f5cb8" />
    <path d="M12 16h8M10 9v14M22 9v14M6.5 12v8M25.5 12v8" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round" />
  </svg>
);

export default SimboloMarca;
