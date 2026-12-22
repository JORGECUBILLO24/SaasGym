import { expect, it } from 'vitest';
import { CONFIGURACION_DEFECTO } from './configuracionApp';
import { lineasContacto, obtenerContacto } from './contacto';

it('devuelve el contacto real sin espacios de sobra', () => {
  expect(obtenerContacto({ email: ' hola@ejemplo.com ', phone: ' +505 1234 5678 ' }))
    .toEqual({ correo: 'hola@ejemplo.com', telefono: '+505 1234 5678' });
});

it.each([
  ['sin configuración', undefined],
  ['vacío', { email: '', phone: null }],
  ['de ejemplo', { email: 'ADMIN@saasgym.com', phone: '+505 0000 0000' }],
  ['incompleto', { email: 'sin-arroba', phone: '123' }],
  ['los valores con que nace la web', CONFIGURACION_DEFECTO],
])('no hay contacto: %s', (_, configuracion) => {
  expect(obtenerContacto(configuracion)).toEqual({ correo: '', telefono: '' });
  expect(lineasContacto(configuracion)).toEqual([]);
});

it('la web no trae un correo ni un teléfono inventados', () => {
  expect(CONFIGURACION_DEFECTO).toMatchObject({ email: '', phone: '' });
});
