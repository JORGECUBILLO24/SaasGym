import { formatearMoneda } from './configuracionApp';
import { fechaDia, fechaYHora } from './fechaLocal';

/** «A-0000123»: la serie, si tiene, y el número con ceros delante. */
export const numeroFiscal = ({ serie, numero }) => `${serie ? `${serie}-` : ''}${String(numero).padStart(7, '0')}`;

const escapar = (valor) => String(valor ?? '')
  .replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&#039;');

/** La factura para imprimir, con todo como quedó guardado al emitirla. */
export const htmlFacturaFiscal = (factura) => {
  const { emisor } = factura;
  const monto = (valor) => escapar(formatearMoneda(valor, factura.moneda));
  const linea = (texto) => (texto ? `<p>${escapar(texto)}</p>` : '');
  return `<!doctype html>
<html lang="es">
  <head>
    <meta charset="utf-8" />
    <title>Factura ${escapar(numeroFiscal(factura))}</title>
    <style>
      * { box-sizing: border-box; }
      body { margin: 0; color: #111; font: 13px/1.5 Arial, Helvetica, sans-serif; }
      main { max-width: 760px; margin: 24px auto; padding: 0 24px; }
      p, h1, h2 { margin: 0; }
      h1 { font-size: 20px; } h2 { font-size: 16px; }
      header, .fila { display: flex; justify-content: space-between; gap: 24px; }
      header { padding-bottom: 16px; border-bottom: 2px solid #111; }
      .derecha { text-align: right; }
      .cliente { margin: 16px 0; }
      table { width: 100%; border-collapse: collapse; }
      th, td { padding: 8px 6px; border-bottom: 1px solid #ccc; text-align: left; }
      th.derecha, td.derecha { text-align: right; }
      .totales { width: 280px; margin: 16px 0 0 auto; }
      .totales .fila { padding: 4px 6px; }
      .totales .total { border-top: 1px solid #111; font-size: 16px; font-weight: bold; }
      footer { margin-top: 28px; padding-top: 12px; border-top: 1px solid #ccc; }
      .anulada { margin: 16px 0; padding: 8px; border: 2px solid #b00; color: #b00; font-size: 18px; font-weight: bold; text-align: center; }
    </style>
  </head>
  <body>
    <main>
      <header>
        <div><h2>${escapar(emisor.razonSocial)}</h2><p>RUC/Cédula: ${escapar(emisor.identificacion)}</p>${linea(emisor.direccion)}${linea(emisor.telefono)}${linea(`Sucursal ${emisor.sucursal}`)}</div>
        <div class="derecha"><h1>FACTURA</h1><h2>${escapar(numeroFiscal(factura))}</h2><p>${escapar(fechaYHora(factura.emitidaEn))}</p></div>
      </header>
      ${factura.anuladaEn ? `<p class="anulada">ANULADA el ${escapar(fechaYHora(factura.anuladaEn))}</p>` : ''}
      <div class="cliente"><p><strong>Cliente:</strong> ${escapar(factura.cliente)}</p>${factura.clienteIdentificacion ? `<p><strong>RUC/Cédula:</strong> ${escapar(factura.clienteIdentificacion)}</p>` : ''}<p><strong>Pago:</strong> ${escapar(factura.metodoPago)}</p></div>
      <table>
        <thead><tr><th>Descripción</th><th class="derecha">Cantidad</th><th class="derecha">Precio</th><th class="derecha">Total</th></tr></thead>
        <tbody>${factura.lineas.map((l) => `<tr><td>${escapar(l.descripcion)}</td><td class="derecha">${escapar(l.cantidad)}</td><td class="derecha">${monto(l.precio)}</td><td class="derecha">${monto(l.total)}</td></tr>`).join('')}</tbody>
      </table>
      <div class="totales">
        <div class="fila"><span>Subtotal</span><span>${monto(factura.subtotal)}</span></div>
        <div class="fila"><span>${escapar(emisor.nombreImpuesto)}</span><span>${monto(factura.impuesto)}</span></div>
        <div class="fila total"><span>Total</span><span>${monto(factura.total)}</span></div>
      </div>
      <footer>
        <p>Autorización ${escapar(factura.autorizacion)}, del ${escapar(emisor.rangoDesde)} al ${escapar(emisor.rangoHasta)}${emisor.vence ? `, vence el ${escapar(fechaDia(emisor.vence))}` : ''}.</p>
        ${linea(emisor.leyenda)}
        <p>Recibo interno: ${escapar(factura.referencia)}</p>
      </footer>
    </main>
  </body>
</html>`;
};
