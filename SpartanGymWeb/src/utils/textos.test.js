import { describe, expect, it } from 'vitest';
import { claseEstado, textoVisible } from './textos';

describe('valores de la API que se muestran', () => {
  it('se escriben con tildes sin tocar el valor', () => {
    expect(textoVisible('Sin membresia')).toBe('Sin membresía');
    expect(textoVisible('Definicion')).toBe('Definición');
    expect(textoVisible('Promocion')).toBe('Promoción');
    expect(textoVisible('Membresias')).toBe('Membresías');
  });

  it('lo que no está en la lista sale igual, también vacío', () => {
    expect(textoVisible('Plan Mensual')).toBe('Plan Mensual');
    expect(textoVisible('')).toBe('');
    expect(textoVisible(undefined)).toBe('');
  });
});

describe('color de un estado: verde operativa, ámbar pendiente, rojo solo error', () => {
  it.each(['Operativa', 'Activo', 'Activa', 'Permitido', 'Presente', 'Completada', 'Confirmado'])('%s es verde', (estado) => {
    expect(claseEstado(estado)).toContain('text-ok');
  });

  it.each(['Pendiente', 'Pendiente de primer pago', 'Próximamente', 'Mantenimiento', 'Vencida', 'Sin membresia', 'Suspendido'])('%s es ámbar', (estado) => {
    expect(claseEstado(estado)).toContain('text-aviso');
  });

  it('un acceso denegado es rojo', () => {
    expect(claseEstado('Denegado')).toContain('text-error');
  });

  it.each(['Inactivo', 'Cancelada', 'Renovada', 'Otro', undefined])('%s es neutro: no es un error', (estado) => {
    expect(claseEstado(estado)).toContain('text-gray-300');
    expect(claseEstado(estado)).not.toMatch(/error|red/);
  });
});
