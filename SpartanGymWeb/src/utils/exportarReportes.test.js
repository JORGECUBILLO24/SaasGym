import { beforeEach, expect, it, vi } from 'vitest';
import { exportarReportePdf } from './exportarReportes';

const estado = vi.hoisted(() => ({ textos: [], configuracion: {} }));

vi.mock('jspdf', () => ({
  jsPDF: class {
    constructor() {
      this.internal = { pageSize: { getWidth: () => 595, getHeight: () => 842 } };
      ['setProperties', 'setDrawColor', 'line', 'setFont', 'setFontSize', 'setTextColor', 'setFillColor', 'rect', 'addImage', 'addPage', 'setPage']
        .forEach((metodo) => { this[metodo] = () => {}; });
    }

    save(archivo) { estado.archivo = archivo; }

    text(texto) { estado.textos.push(...[texto].flat()); }

    splitTextToSize(texto) { return [texto]; }

    getNumberOfPages() { return 1; }
  },
}));

vi.mock('./configuracionApp', async (original) => ({ ...(await original()), leerConfiguracionApp: () => estado.configuracion }));

const textosCon = async (contacto) => {
  estado.configuracion = { gymName: 'Gimnasio Demo', currency: 'NIO', ...contacto };
  await exportarReportePdf({ id: 'R-1', titulo: 'Reporte demo', tipo: 'Socios', createdBy: 'Cuenta Demo' });
  return estado.textos;
};

beforeEach(() => { estado.textos = []; });

it.each([
  ['de ejemplo', { email: 'admin@saasgym.com', phone: '+505 0000 0000' }],
  ['de ejemplo anteriores', { email: 'Admin@SpartanGym.com', phone: '+505 0000 0000' }],
  ['vacíos', { email: '', phone: '' }],
  ['que faltan', {}],
])('el PDF no imprime datos de contacto %s', async (_, contacto) => {
  const textos = await textosCon(contacto);

  expect(textos).toContain('Gimnasio Demo');
  expect(textos.filter((texto) => !texto || /@|0000/.test(texto))).toEqual([]);
});

it('el PDF imprime el correo real del gimnasio', async () => {
  expect(await textosCon({ email: 'hola@ejemplo.test' })).toContain('hola@ejemplo.test');
});

it('de noche, el archivo lleva la fecha de Nicaragua y no la de mañana', async () => {
  await exportarReportePdf({ id: 'R-1', titulo: 'Reporte demo', tipo: 'Socios', createdBy: 'Cuenta Demo', createdAt: '2026-12-23T05:50:00Z' });

  expect(estado.archivo).toBe('reporte-demo-2026-12-22.pdf');
});
