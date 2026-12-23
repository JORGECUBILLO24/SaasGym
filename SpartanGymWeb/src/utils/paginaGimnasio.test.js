import { describe, expect, it } from 'vitest';
import { completarEnlace, enlaceWhatsapp, paginaParaEditar, vistaPrevia, whatsappLegible } from './paginaGimnasio';

const EDITABLE = {
  planes: [{ id: 1, nombre: 'Mensual', precio: 900, duracionDias: 30 }, { id: 2, nombre: 'Interno', precio: 1, duracionDias: 1 }],
  horario: { hoy: '2026-12-24', abierto: true, semana: [] },
  sucursales: [{ nombre: 'Centro', direccion: 'Frente al parque', telefono: null }],
};

describe('página de un gimnasio', () => {
  it('nunca editada, se abre con la de siempre y todo a la vista', () => {
    const pagina = paginaParaEditar(null);
    expect(pagina).toMatchObject({ estilo: 'DISCO', titulo: '', fotoPrincipal: null, galeria: [], planesOcultos: [] });
    expect(Object.values(pagina.mostrar)).toEqual([true, true, true, true, true]);
  });

  it.each([['8888 1111', 'https://wa.me/50588881111'], ['+1 305 555 0100', 'https://wa.me/13055550100'], ['', '']])('WhatsApp %s', (valor, enlace) => {
    expect(enlaceWhatsapp(valor)).toBe(enlace);
  });

  it('el WhatsApp guardado se lee como un teléfono', () => {
    expect(whatsappLegible('50588881111')).toBe('+505 8888 1111');
    expect(whatsappLegible('13055550100')).toBe('+13055550100');
    expect(whatsappLegible(undefined)).toBe('');
  });

  it.each([['facebook.com/x', 'https://facebook.com/x'], [' https://a.com ', 'https://a.com'], ['http://a.com', 'http://a.com'], ['javascript:alert(1)', 'javascript:alert(1)'], ['@migym', '@migym']])(
    'completa el enlace %s solo si le falta https', (valor, enlace) => { expect(completarEnlace(valor)).toBe(enlace); });

  it('la vista previa esconde lo mismo que la API', () => {
    const pagina = { ...paginaParaEditar(null), whatsapp: '8888 1111', mapa: 'https://maps.app.goo.gl/a', galeria: [{ nombre: 'Pesas', imagen: 'data:a' }], planesOcultos: [2] };
    expect(vistaPrevia(EDITABLE, pagina).datos.planes.map((p) => p.nombre)).toEqual(['Mensual']);
    const nada = Object.fromEntries(Object.keys(pagina.mostrar).map((clave) => [clave, false]));
    const { datos } = vistaPrevia(EDITABLE, { ...pagina, mostrar: nada });
    expect(datos).toMatchObject({ planes: [], horario: null, sucursales: [], pagina: { whatsapp: '', mapa: '', contacto: false, galeria: [] } });
  });
});
