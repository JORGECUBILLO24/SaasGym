import { describe, expect, it } from 'vitest';
import {
  atencion, estadoGimnasio, etiquetaSuscripcion, filtrarGimnasios, necesitanAtencion, ordenarGimnasios, plazo, suscripcionDe,
} from './suscripcion';

const AHORA = new Date('2027-03-15T18:00:00Z');
const gimnasio = (cambios = {}, suscripcion = {}) => ({
  id: cambios.nombre || 'g', nombre: 'Gimnasio', slug: 'gimnasio', activo: true, sucursales: 1, sociosConAccesoHoy: 10,
  fechaAlta: '2026-01-10T15:00:00Z', ultimaActividad: '2027-03-15T15:00:00Z', ...cambios,
  suscripcion: { estado: 'AL_DIA', enPrueba: false, proximoCobro: '2027-04-15', diasRestantes: 31, total: 10, monedaCobro: 'USD', porDarDeBaja: false, ...suscripcion },
});

describe('plazo', () => {
  it.each([[5, 'en 5 días'], [1, 'mañana'], [0, 'hoy'], [-1, 'ayer'], [-3, 'hace 3 días']])('%i → %s', (dias, texto) => {
    expect(plazo(dias)).toBe(texto);
  });
});

describe('estado del gimnasio y de la suscripción', () => {
  it('los dos tipos de suspensión se distinguen', () => {
    expect(estadoGimnasio(gimnasio()).etiqueta).toBe('Activo');
    expect(estadoGimnasio(gimnasio({ activo: false })).etiqueta).toBe('Suspendido');
    expect(estadoGimnasio(gimnasio({}, { estado: 'SUSPENDIDO_POR_PAGO' })).etiqueta).toBe('Suspendido');
    expect(etiquetaSuscripcion(gimnasio({}, { estado: 'SUSPENDIDO_POR_PAGO' }).suscripcion).etiqueta).toBe('Sin pagar');
    expect(etiquetaSuscripcion(gimnasio({}, { estado: 'SUSPENDIDO_POR_PAGO', porDarDeBaja: true }).suscripcion).etiqueta).toBe('Por dar de baja');
  });

  it('una prueba que termina se dice como prueba, no como cobro', () => {
    expect(etiquetaSuscripcion({ estado: 'POR_VENCER', enPrueba: true }).etiqueta).toBe('Prueba por terminar');
    expect(etiquetaSuscripcion({ estado: 'VENCIDO', enPrueba: true }).etiqueta).toBe('Prueba terminada');
  });

  it('sin suscripción en la respuesta cuenta como sin cobro', () => {
    expect(suscripcionDe({}).estado).toBe('SIN_COBRO');
  });
});

describe('necesitan atención', () => {
  it('al día y con actividad, no', () => {
    expect(atencion(gimnasio(), AHORA)).toBeNull();
    expect(atencion(gimnasio({}, { estado: 'SIN_COBRO', diasRestantes: null }), AHORA)).toBeNull();
  });

  it('por vencer, vencido y suspendido por pago, sí, y lo dicen', () => {
    expect(atencion(gimnasio({}, { estado: 'POR_VENCER', diasRestantes: 5 }), AHORA).motivos).toEqual(['El pago vence en 5 días']);
    expect(atencion(gimnasio({}, { estado: 'POR_VENCER', diasRestantes: 0, enPrueba: true }), AHORA).motivos).toEqual(['La prueba termina hoy']);
    expect(atencion(gimnasio({}, { estado: 'VENCIDO', diasRestantes: -2 }), AHORA).motivos).toEqual(['El pago venció hace 2 días']);
    expect(atencion(gimnasio({}, { estado: 'SUSPENDIDO_POR_PAGO', diasRestantes: -9 }), AHORA).motivos).toEqual(['Suspendido: el pago venció hace 9 días']);
    expect(atencion(gimnasio({}, { estado: 'SUSPENDIDO_POR_PAGO', diasRestantes: -40, porDarDeBaja: true }), AHORA).motivos)
      .toEqual(['Por dar de baja: el pago venció hace 40 días']);
  });

  it('14 días sin actividad, sí; 13, no', () => {
    expect(atencion(gimnasio({ ultimaActividad: '2027-03-02T18:00:00Z' }), AHORA)).toBeNull();
    expect(atencion(gimnasio({ ultimaActividad: '2027-03-01T18:00:00Z' }), AHORA).motivos).toEqual(['Sin actividad hace 14 días']);
  });

  it('el que nunca tuvo actividad cuenta desde su alta', () => {
    expect(atencion(gimnasio({ ultimaActividad: null, fechaAlta: '2027-03-10T18:00:00Z' }), AHORA)).toBeNull();
    expect(atencion(gimnasio({ ultimaActividad: null, fechaAlta: '2027-02-10T18:00:00Z' }), AHORA).motivos).toEqual(['Sin actividad desde su alta']);
  });

  it('el suspendido a mano no: ya se decidió', () => {
    expect(atencion(gimnasio({ activo: false }, { estado: 'VENCIDO', diasRestantes: -1 }), AHORA)).toBeNull();
  });

  it('salen una vez cada uno, lo más urgente primero', () => {
    const lista = [
      gimnasio({ nombre: 'Quieto', ultimaActividad: '2027-01-01T18:00:00Z' }),
      gimnasio({ nombre: 'Cinco' }, { estado: 'POR_VENCER', diasRestantes: 5 }),
      gimnasio({ nombre: 'Vencido', ultimaActividad: '2027-01-01T18:00:00Z' }, { estado: 'VENCIDO', diasRestantes: -1 }),
      gimnasio({ nombre: 'Dos' }, { estado: 'POR_VENCER', diasRestantes: 2 }),
      gimnasio({ nombre: 'Bien' }),
    ];
    const atender = necesitanAtencion(lista, AHORA);
    expect(atender.map(({ gimnasio: { nombre } }) => nombre)).toEqual(['Vencido', 'Dos', 'Cinco', 'Quieto']);
    expect(atender[0].motivos).toHaveLength(2);
  });
});

describe('buscar, filtrar y ordenar', () => {
  const lista = [
    gimnasio({ nombre: 'Ñandú Fitness', slug: 'nandu', sociosConAccesoHoy: 3 }, { estado: 'POR_VENCER', diasRestantes: 2, proximoCobro: '2027-03-17' }),
    gimnasio({ nombre: 'Atlas', slug: 'atlas-norte', sociosConAccesoHoy: 90, activo: false }),
    gimnasio({ nombre: 'Énfasis', slug: 'enfasis', sociosConAccesoHoy: 20, ultimaActividad: null }, { estado: 'SIN_COBRO', diasRestantes: null, proximoCobro: null }),
  ];
  const nombres = (resultado) => resultado.map(({ nombre }) => nombre);

  it('busca por nombre o identificador, sin tildes ni mayúsculas', () => {
    expect(nombres(filtrarGimnasios(lista, { busqueda: ' ENFASIS ' }, AHORA))).toEqual(['Énfasis']);
    expect(nombres(filtrarGimnasios(lista, { busqueda: 'norte' }, AHORA))).toEqual(['Atlas']);
  });

  it('filtra por estado', () => {
    expect(nombres(filtrarGimnasios(lista, { filtro: 'por-vencer' }, AHORA))).toEqual(['Ñandú Fitness']);
    expect(nombres(filtrarGimnasios(lista, { filtro: 'suspendidos' }, AHORA))).toEqual(['Atlas']);
    expect(nombres(filtrarGimnasios(lista, { filtro: 'sin-cobro' }, AHORA))).toEqual(['Énfasis']);
    expect(nombres(filtrarGimnasios(lista, { filtro: 'inventado' }, AHORA))).toHaveLength(3);
  });

  it('ordena sin cambiar la lista original, y lo que no tiene dato va al final en los dos sentidos', () => {
    expect(nombres(ordenarGimnasios(lista, 'nombre'))).toEqual(['Atlas', 'Énfasis', 'Ñandú Fitness']);
    expect(nombres(ordenarGimnasios(lista, 'socios', true))).toEqual(['Atlas', 'Énfasis', 'Ñandú Fitness']);
    expect(nombres(ordenarGimnasios(lista, 'cobro'))).toEqual(['Ñandú Fitness', 'Atlas', 'Énfasis']);
    expect(nombres(ordenarGimnasios(lista, 'cobro', true))).toEqual(['Atlas', 'Ñandú Fitness', 'Énfasis']);
    expect(nombres(lista)[0]).toBe('Ñandú Fitness');
  });
});
