import { describe, expect, it } from 'vitest';
import { rutaAcceso, rutaInicio } from './rutasPorRol';

describe('rutas por rol', () => {
  it('cada rol empieza en su panel', () => {
    expect(rutaInicio('ROLE_SUPERADMIN')).toBe('/plataforma');
    expect(rutaInicio('ROLE_ADMIN')).toBe('/admin');
    expect(rutaInicio('role_recepcionista')).toBe('/recepcion');
  });

  it('un rol sin panel web, o ninguno, va al login', () => {
    expect(rutaInicio('ROLE_SOCIO')).toBe('/login');
    expect(rutaInicio(undefined)).toBe('/login');
  });

  it('la plataforma tiene su propia puerta', () => {
    expect(rutaAcceso('ROLE_SUPERADMIN')).toBe('/plataforma/acceso');
    expect(rutaAcceso('ROLE_ADMIN')).toBe('/login');
    expect(rutaAcceso(null)).toBe('/login');
  });
});
