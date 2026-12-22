const mesDe = (mes, opciones) => new Intl.DateTimeFormat('es-NI', { timeZone: 'UTC', ...opciones })
  .format(new Date(`${mes}-01T00:00:00Z`)).replace('.', '').replace('sept', 'sep');

/** Barras de 12 meses. Se rotulan la más alta y la del mes actual; las demás, al pasar el mouse. */
const SociosPorMes = ({ meses }) => {
  const mayor = Math.max(...meses.map(({ cantidad }) => cantidad), 0);
  const masAlta = meses.findLastIndex(({ cantidad }) => cantidad === mayor);
  return (
    <ol aria-label="Socios nuevos por mes" className="pf-barras">
      {meses.map(({ mes, cantidad }, indice) => {
        const nombre = `${mesDe(mes, { month: 'short' })} ${mes.slice(0, 4)}`;
        const texto = `${cantidad} ${cantidad === 1 ? 'socio nuevo' : 'socios nuevos'}`;
        return (
          <li key={mes} aria-label={`${nombre}: ${texto}`}>
            <span aria-hidden="true" className="pf-barras-hueco">
              {(indice === meses.length - 1 || (mayor > 0 && indice === masAlta)) && cantidad}
              <span className="pf-barra" style={{ height: `${mayor ? (cantidad / mayor) * 82 : 0}%` }} />
            </span>
            <span aria-hidden="true" className="pf-barras-mes">{mesDe(mes, { month: 'short' })}</span>
            <span aria-hidden="true" className="pf-barras-globo">{nombre}: {cantidad}</span>
          </li>
        );
      })}
    </ol>
  );
};

export default SociosPorMes;
