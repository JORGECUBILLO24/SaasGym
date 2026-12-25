export const Campo = ({ etiqueta, children }) => <label className="pf-campo"><span>{etiqueta}</span>{children}</label>;

export const Entrada = ({ onValor, ...props }) => <input {...props} onChange={(evento) => onValor(evento.target.value)} className="pf-entrada" />;

export const SelectorMoneda = ({ valor, onValor, etiqueta = 'Moneda de cobro' }) => (
  <Campo etiqueta={etiqueta}>
    <select value={valor} onChange={(evento) => onValor(evento.target.value)} className="pf-entrada">
      <option value="NIO">Córdobas (C$)</option>
      <option value="USD">Dólares (US$)</option>
    </select>
  </Campo>
);

export const Casilla = ({ marcada, onCambio, titulo, detalle, ...props }) => (
  <label className="pf-opcion">
    <input type="checkbox" checked={marcada} onChange={(evento) => onCambio(evento.target.checked)} {...props} />
    <span><strong>{titulo}</strong>{detalle && <span className="pf-nota block">{detalle}</span>}</span>
  </label>
);
