import { render } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { conceptoMembresia, crearHtmlFacturaMembresia, descargarFacturaMembresiaPdf, FacturaMembresiaModal } from './FacturaMembresia';

const pdf = vi.hoisted(() => ({ textos: [] }));

vi.mock('jspdf', () => ({
  jsPDF: class {
    constructor() {
      const nada = () => {};
      this.internal = { pageSize: { getWidth: () => 595 } };
      ['setDrawColor', 'setLineWidth', 'line', 'setFont', 'setFontSize', 'setTextColor', 'setFillColor', 'rect', 'roundedRect', 'addImage', 'save']
        .forEach((metodo) => { this[metodo] = nada; });
    }

    text(texto) { pdf.textos.push(String(texto)); }
  },
}));

const monto = (valor) => `C$ ${Number(valor || 0).toFixed(2)}`;
const factura = (tipoMembresia) => ({ numeroFactura: 'FAC-1', socio: 'Socio Demo', tipoMembresia, subtotal: 10, impuesto: 0, total: 10 });
const nada = () => {};
// Con el nombre de producto habría logo por defecto, y jsdom no carga imágenes.
const GIMNASIO = { gymName: 'Gimnasio Demo' };

const PLANES = [
  ['Membresía Anual - Premium', 'Membresía Anual - Premium'],
  ['Mensual', 'Membresía Mensual'],
  ['', 'Membresía'],
];

describe('concepto de la factura de membresía', () => {
  it.each([...PLANES, ['MEMBRESIA anual', 'MEMBRESIA anual'], ['  membresía VIP ', 'membresía VIP'], [undefined, 'Membresía']])(
    'del plan «%s»', (plan, esperado) => {
      expect(conceptoMembresia(plan)).toBe(esperado);
    },
  );

  it.each(PLANES)('al imprimir, plan «%s»', (plan, esperado) => {
    const doc = new DOMParser().parseFromString(crearHtmlFacturaMembresia(factura(plan), GIMNASIO, monto), 'text/html');
    expect(doc.querySelector('tbody td').textContent).toBe(esperado);
  });

  it.each(PLANES)('en la ventana, plan «%s»', (plan, esperado) => {
    const { container } = render(
      <FacturaMembresiaModal factura={factura(plan)} configuracion={GIMNASIO} formatearMonto={monto} onClose={nada} onPrint={nada} onDownload={nada} />,
    );
    expect(container.querySelector('tbody td').textContent).toBe(esperado);
  });

  it.each(PLANES)('en el PDF, plan «%s»', async (plan, esperado) => {
    pdf.textos.length = 0;
    await descargarFacturaMembresiaPdf(factura(plan), GIMNASIO, monto);
    expect(pdf.textos[pdf.textos.indexOf('TOTAL') + 1]).toBe(esperado);
    expect(pdf.textos).toContain(`Plan: ${plan || '—'}`);
    expect(pdf.textos.filter((texto) => texto.startsWith('Membresía:'))).toEqual([]);
  });
});
