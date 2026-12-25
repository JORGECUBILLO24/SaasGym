/** Parte el texto en bloques: una línea en blanco los separa, «# » abre un subtítulo y «- » un punto. */
const partir = (texto) => texto.replace(/\r/g, '').split('\n').reduce((bloques, linea) => {
  const contenido = linea.trim();
  const ultimo = bloques.at(-1);
  if (!contenido) return ultimo ? [...bloques, null] : bloques;
  if (contenido.startsWith('# ')) return [...bloques, { tipo: 'titulo', lineas: [contenido.slice(2)] }];
  const tipo = contenido.startsWith('- ') ? 'puntos' : 'parrafo';
  const limpia = tipo === 'puntos' ? contenido.slice(2) : contenido;
  if (ultimo?.tipo !== tipo) return [...bloques, { tipo, lineas: [limpia] }];
  return [...bloques.slice(0, -1), { tipo, lineas: [...ultimo.lineas, limpia] }];
}, []).filter(Boolean);

/** Un texto escrito a mano en la plataforma. Nunca se interpreta como HTML. */
const TextoFormato = ({ texto }) => partir(texto).map(({ tipo, lineas }, i) => {
  if (tipo === 'titulo') return <h2 key={i}>{lineas[0]}</h2>;
  if (tipo === 'puntos') return <ul key={i}>{lineas.map((linea, j) => <li key={j}>{linea}</li>)}</ul>;
  return <p key={i}>{lineas.join(' ')}</p>;
});

export default TextoFormato;
