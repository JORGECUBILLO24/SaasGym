import { render } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { crearHtmlFacturaMembresia, descargarFacturaMembresiaPdf, FacturaMembresiaModal } from './FacturaMembresia';
import { crearHtmlFactura, descargarFacturaPdf, FacturaComercialVista } from './VentaProductosCompartida';

const pdf = vi.hoisted(() => ({ textos: [] }));

vi.mock('jspdf', () => ({
  jsPDF: class {
    constructor() {
      const nada = () => {};
      this.internal = { pageSize: { getWidth: () => 595, getHeight: () => 842 } };
      ['setDrawColor', 'setLineWidth', 'line', 'setFont', 'setFontSize', 'setTextColor', 'setFillColor', 'rect', 'roundedRect', 'addImage', 'addPage', 'setPage', 'save']
        .forEach((metodo) => { this[metodo] = nada; });
    }

    text(texto, x, y) { pdf.textos.push({ texto: String(texto), x, y }); }

    splitTextToSize(texto) { return [texto]; }

    getNumberOfPages() { return 1; }
  },
}));

const monto = (valor) => `C$ ${Number(valor || 0).toFixed(2)}`;
const membresia = { numeroFactura: 'FAC-1', socio: 'Socio Demo', tipoMembresia: 'Mensual', subtotal: 10, impuesto: 0, total: 10 };
const venta = { numeroFactura: 'VTA-1', clienteNombre: 'Cliente Demo', sucursal: 'Sucursal Demo', subtotal: 10, impuesto: 0, total: 10, detalles: [] };
const GIMNASIO = 'Gimnasio Demo';

const lineasDe = (raiz) => {
  const titulo = [...raiz.querySelectorAll('article h2, main h2')].find((nodo) => nodo.textContent === GIMNASIO);
  return [...titulo.parentElement.querySelectorAll('p')].map((nodo) => nodo.textContent);
};
const deHtml = (html) => lineasDe(new DOMParser().parseFromString(html, 'text/html'));
const nada = () => {};

// Cada salida devuelve las líneas que quedan bajo el nombre del gimnasio, incluidas las vacías.
const lineasPdf = async (descargar) => {
  pdf.textos.length = 0;
  await descargar();
  const columna = pdf.textos.filter(({ x }) => x === 42);
  const inicio = columna.findIndex(({ texto, y }) => texto === GIMNASIO && y > 100);
  const encabezado = columna[inicio].y;
  const bloque = columna.slice(inicio + 1).filter(({ y }) => y - encabezado < 60);
  // Sin huecos: la primera va a 16 puntos del nombre y cada una a 15 de la anterior.
  bloque.forEach(({ y }, i) => expect(y).toBe(encabezado + 16 + i * 15));
  return bloque.map(({ texto }) => texto);
};

const SALIDAS = [
  ['membresía, impresión', [], (c) => deHtml(crearHtmlFacturaMembresia(membresia, c, monto))],
  ['membresía, PDF', [], (c) => lineasPdf(() => descargarFacturaMembresiaPdf(membresia, c, monto))],
  ['membresía, pantalla', [], (c) => lineasDe(render(
    <FacturaMembresiaModal factura={membresia} configuracion={c} formatearMonto={monto} onClose={nada} onPrint={nada} onDownload={nada} />,
  ).container)],
  ['venta, impresión', ['Sucursal Demo'], (c) => deHtml(crearHtmlFactura(venta, c, monto, monto))],
  ['venta, PDF', ['Sucursal Demo'], (c) => lineasPdf(() => descargarFacturaPdf(venta, c, monto, monto))],
  ['venta, pantalla', ['Sucursal Demo'], (c) => lineasDe(render(
    <FacturaComercialVista factura={venta} configuracion={c} formatearMonto={monto} formatearMontoConMoneda={monto} />,
  ).container)],
];

describe.each(SALIDAS)('contacto en la factura de %s', (_, resto, lineas) => {
  beforeEach(() => vi.clearAllMocks());

  it.each([
    ['con los dos datos los imprime', { email: 'hola@ejemplo.com', phone: '+505 1234 5678' }, ['hola@ejemplo.com', '+505 1234 5678']],
    ['sin teléfono solo sale el correo', { email: 'hola@ejemplo.com', phone: '' }, ['hola@ejemplo.com']],
    ['sin correo solo sale el teléfono', { phone: '+505 1234 5678' }, ['+505 1234 5678']],
    ['sin ninguno no queda una línea en blanco', {}, []],
    ['los de ejemplo no son un contacto', { email: 'admin@saasgym.com', phone: '+505 0000 0000' }, []],
    ['tampoco el correo de ejemplo anterior', { email: 'Admin@SpartanGym.com', phone: null }, []],
  ])('%s', async (_caso, contacto, esperadas) => {
    expect(await lineas({ gymName: GIMNASIO, currency: 'NIO', ...contacto })).toEqual([...esperadas, ...resto]);
  });
});

describe.each([
  ['membresía, impresión', (c) => new DOMParser().parseFromString(crearHtmlFacturaMembresia(membresia, c, monto), 'text/html').body.textContent],
  ['membresía, PDF', async (c) => { pdf.textos.length = 0; await descargarFacturaMembresiaPdf(membresia, c, monto); return pdf.textos.map((t) => t.texto).join('\n'); }],
  ['membresía, pantalla', (c) => render(<FacturaMembresiaModal factura={membresia} configuracion={c} formatearMonto={monto} onClose={nada} onPrint={nada} onDownload={nada} />).container.textContent],
  ['venta, impresión', (c) => new DOMParser().parseFromString(crearHtmlFactura(venta, c, monto, monto), 'text/html').body.textContent],
  ['venta, PDF', async (c) => { pdf.textos.length = 0; await descargarFacturaPdf(venta, c, monto, monto); return pdf.textos.map((t) => t.texto).join('\n'); }],
  ['venta, pantalla', (c) => render(<FacturaComercialVista factura={venta} configuracion={c} formatearMonto={monto} formatearMontoConMoneda={monto} />).container.textContent],
])('factura de %s sin logo', (_, texto) => {
  it('escribe el nombre del gimnasio una sola vez', async () => {
    expect((await texto({ gymName: GIMNASIO, currency: 'NIO' })).split(GIMNASIO)).toHaveLength(2);
  });
});

describe('factura en pantalla sin logo', () => {
  it('no dibuja un recuadro vacío', () => {
    const { container } = render(<FacturaMembresiaModal factura={membresia} configuracion={{ gymName: GIMNASIO }} formatearMonto={monto} onClose={nada} onPrint={nada} onDownload={nada} />);
    expect([...container.querySelectorAll('article header div')].filter((div) => !div.childNodes.length)).toEqual([]);
    const venta2 = render(<FacturaComercialVista factura={venta} configuracion={{ gymName: GIMNASIO }} formatearMonto={monto} formatearMontoConMoneda={monto} />);
    expect([...venta2.container.querySelectorAll('article header div')].filter((div) => !div.childNodes.length)).toEqual([]);
  });
});
