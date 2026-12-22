/** El rol de la cuenta que administra la plataforma. No pertenece a ningún gimnasio. */
export const ROL_PLATAFORMA = 'ROLE_SUPERADMIN';

const PANELES: Record<string, string> = {
  [ROL_PLATAFORMA]: '/plataforma',
  ROLE_ADMIN: '/admin',
  ROLE_RECEPCIONISTA: '/recepcion',
};

const normalizar = (rol: string | null | undefined): string => String(rol ?? '').toUpperCase();

export const esPlataforma = (rol: string | null | undefined): boolean => normalizar(rol) === ROL_PLATAFORMA;

/** El panel de cada rol; quien no tiene panel web va al login. */
export const rutaInicio = (rol: string | null | undefined): string => PANELES[normalizar(rol)] ?? '/login';

/** Por dónde vuelve a entrar cada rol cuando su sesión termina. */
export const rutaAcceso = (rol: string | null | undefined): string => (esPlataforma(rol) ? '/plataforma/acceso' : '/login');
