import { cerrarSesionActual } from '../utils/cuentaActual';
import { rutaAcceso } from '../utils/rutasPorRol';
import type { Sucursal, SucursalDisponible, SesionUsuario, TipoMembresia, UsuarioGuardado } from '../types/domain';

// La API se llama por el MISMO dominio del web (/api): en Vercel, vercel.json reenvía /api a
// Render y en desarrollo lo hace el proxy de Vite. Así la cookie de sesión HttpOnly es de primera
// parte (Safari/iPhone bloquea las de otro dominio).
const FALLBACK_API_BASE_URL = '/api';
const DEFAULT_GYM_SLUG = String(import.meta.env.VITE_DEFAULT_GYM_SLUG ?? 'spartan-gym').trim();

const normalizeApiBaseUrl = (rawValue: unknown): string => {
  const value = String(rawValue ?? '').trim();
  if (!value) return FALLBACK_API_BASE_URL;
  const limpio = value.replace(/\/+$/, '');
  // Una URL absoluta de OTRO dominio rompería la cookie de sesión en producción: se ignora y se
  // usa el reenvío /api (configurado en vercel.json).
  if (import.meta.env.PROD && /^https?:\/\//i.test(limpio) && typeof window !== 'undefined') {
    try {
      if (new URL(limpio).origin !== window.location.origin) {
        console.warn('VITE_API_BASE_URL apunta a otro dominio; se usa /api (reenvío de vercel.json).');
        return FALLBACK_API_BASE_URL;
      }
    } catch {
      return FALLBACK_API_BASE_URL;
    }
  }
  return limpio;
};

const API_BASE_URL = normalizeApiBaseUrl(import.meta.env.VITE_API_BASE_URL);

// Archivos estáticos de la API (animaciones de ejercicios): viven en la raíz del servidor, fuera de /api.
export const urlArchivoApi = (ruta: string | null | undefined): string | null => {
  const valor = String(ruta ?? '').trim();
  if (!valor) return null;
  if (/^(https?:|data:)/i.test(valor)) return valor;
  const raiz = API_BASE_URL.replace(/\/api$/, '');
  return `${raiz}/${valor.replace(/^\/+/, '')}`;
};

/** Imagen fija de la interfaz: todas las sirve la API en /imagenes (no van dentro del build). */
export const imagenApi = (nombre: string): string => urlArchivoApi(`imagenes/${nombre}`) as string;

/**
 * La sesión del web vive en una cookie HttpOnly que pone la API (el JavaScript no la puede leer).
 * Aquí solo se guardan los datos visibles del usuario (id, correo, rol) para pintar la interfaz.
 * El token en localStorage queda solo para sesiones iniciadas antes de este cambio.
 */
export const authStorage = {
  getGymSlug: (): string => localStorage.getItem('saasgym_gym_slug') || DEFAULT_GYM_SLUG,
  /** El gimnasio que de verdad se conoce: el que recuerda el navegador o el que fija el despliegue. Vacío si ninguno. */
  getGymSlugConocido: (): string =>
    localStorage.getItem('saasgym_gym_slug') || String(import.meta.env.VITE_DEFAULT_GYM_SLUG ?? '').trim(),
  setGymSlug: (slug: string): void => {
    const normalized = String(slug ?? '').trim().toLowerCase();
    if (!normalized) return;
    // La sucursal elegida es de un gimnasio: en otro dejaría Finanzas y Reportes en cero.
    if (normalized !== localStorage.getItem('saasgym_gym_slug')) localStorage.removeItem('global_sucursal_id');
    localStorage.setItem('saasgym_gym_slug', normalized);
  },
  getToken: (): string | null => localStorage.getItem('saasgym_token'),
  haySesion: (): boolean => Boolean(localStorage.getItem('saasgym_user')),
  getUser: (): UsuarioGuardado | null => {
    const rawUser = localStorage.getItem('saasgym_user');
    if (!rawUser) return null;

    try {
      return JSON.parse(rawUser) as UsuarioGuardado;
    } catch {
      return null;
    }
  },
  setSession: ({ id, token, email, rol }: SesionUsuario): void => {
    if (token) {
      localStorage.setItem('saasgym_token', token);
    } else {
      localStorage.removeItem('saasgym_token');
    }
    localStorage.setItem('saasgym_user', JSON.stringify({ id, email, rol }));
  },
  clear: (): void => {
    localStorage.removeItem('saasgym_token');
    localStorage.removeItem('saasgym_user');
  },
};

// Error de la API con el mismo mensaje de siempre en `.message`, más el status HTTP y el
// `codigo` estable del contrato de errores (RFC 9457). Los usos existentes de
// `error.message` no cambian. Un fallo de red (CORS, sin conexión) NO es un ApiError: no
// tiene `status`, y así la pantalla puede distinguirlo de un rechazo de la API.
export class ApiError extends Error {
  readonly status: number;
  readonly codigo: string | null;

  constructor(message: string, status: number, codigo: string | null = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.codigo = codigo;
  }
}

export interface ApiRequestOptions extends Omit<RequestInit, 'headers'> {
  headers?: Record<string, string>;
  /** No enviar el token (endpoints públicos) ni tratar un 401 como sesión vencida. */
  skipAuth?: boolean;
  /** No enviar el header X-Sucursal-Id con la sucursal global elegida. */
  ignoreSucursal?: boolean;
}

/**
 * No llegó respuesta. Es un TypeError, como el de fetch, y sin `status`: así las pantallas lo siguen
 * reconociendo como un fallo de conexión.
 */
export class SinRespuestaError extends TypeError {
  readonly sinRespuesta = true;
}

/** Qué decir cuando no hay respuesta: solo con Idempotency-Key se puede prometer que no se duplica. */
const mensajeSinRespuesta = (path: string, metodo: string, conClave: boolean): string => {
  const inicio = typeof navigator !== 'undefined' && navigator.onLine === false
    ? 'No hay conexión a internet.'
    : 'No hubo respuesta del servidor.';
  if (conClave) return `${inicio} Lo que escribiste sigue aquí: puedes reintentar sin que se duplique.`;
  if (metodo === 'GET' || path.startsWith('/auth/')) return `${inicio} Revisa tu conexión e inténtalo de nuevo.`;
  return `${inicio} Lo que escribiste sigue aquí; antes de reintentar, revisa si ya se guardó.`;
};

/** La cabecera que repite un reintento (ver utils/envios.js). */
const conClave = (clave?: string): Record<string, string> => (clave ? { 'Idempotency-Key': clave } : {});

interface ProblemaRespuesta {
  detail?: string;
  codigo?: string | null;
}

const CODIGOS_SIN_SERVICIO = ['SUSCRIPCION_VENCIDA', 'GIMNASIO_NO_DISPONIBLE'];

export async function apiRequest<T = unknown>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const token = options.skipAuth ? null : authStorage.getToken();
  const gymSlug = authStorage.getGymSlug();
  const sucursalId = localStorage.getItem('global_sucursal_id');
  const { skipAuth, ignoreSucursal, ...fetchOptions } = options;
  const normalizedPath = String(path ?? '').startsWith('/') ? path : `/${String(path ?? '')}`;
  const sinRespuesta = () => mensajeSinRespuesta(
    normalizedPath, String(fetchOptions.method || 'GET').toUpperCase(), Boolean(fetchOptions.headers?.['Idempotency-Key']),
  );
  const pedido: RequestInit = {
    // Manda la cookie de sesión HttpOnly.
    credentials: 'include',
    ...fetchOptions,
    headers: {
      // Marca las peticiones del panel web: la API exige este header para aceptar la cookie en
      // operaciones que cambian datos (protección CSRF) y no devuelve el token en el cuerpo.
      'X-Requested-With': 'XMLHttpRequest',
      // application/json va primero: si problem+json tuviera más prioridad, Spring también
      // negociaría las respuestas EXITOSAS como problem+json. Basta con que problem+json
      // aparezca en la lista para que la API devuelva los errores en formato RFC 9457.
      Accept: 'application/json, application/problem+json;q=0.9, */*;q=0.8',
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(gymSlug ? { 'X-Gimnasio-Slug': gymSlug } : {}),
      ...(sucursalId && !ignoreSucursal ? { 'X-Sucursal-Id': sucursalId } : {}),
      ...fetchOptions.headers,
    },
  };
  let response: Response;
  try {
    response = await fetch(`${API_BASE_URL}${normalizedPath}`, pedido);
  } catch (error) {
    // Cancelar a propósito no es un fallo de red.
    if (error instanceof TypeError) throw new SinRespuestaError(sinRespuesta());
    throw error;
  }

  if (!response.ok) {
    if (response.status === 401 && !skipAuth) {
      // La sesión vive en dos lugares (token/usuario y la cuenta actual): se limpian ambos.
      const acceso = rutaAcceso(authStorage.getUser()?.rol);
      const problema = (await response.json().catch(() => null)) as ProblemaRespuesta | null;
      // El gimnasio se quedó sin servicio: decir que la sesión expiró haría que lo intente en vano.
      const motivo = CODIGOS_SIN_SERVICIO.includes(problema?.codigo ?? '') ? problema?.detail : undefined;
      cerrarSesionActual('sesion-expirada', motivo);
      window.location.href = acceso;
      throw new ApiError(
        motivo || 'Sesión expirada. Por favor, inicia sesión de nuevo.',
        401,
        (motivo && problema?.codigo) || 'NO_AUTENTICADO',
      );
    }
    const tipoError = response.headers.get('content-type') || '';
    if (tipoError.includes('application/problem+json')) {
      const problema = (await response.json().catch(() => null)) as ProblemaRespuesta | null;
      // Contraseña temporal sin cambiar: la API bloquea todo hasta que se cambie.
      if (problema?.codigo === 'CAMBIO_PASSWORD_REQUERIDO' && window.location.pathname !== '/cambiar-contrasena') {
        window.location.href = '/cambiar-contrasena';
      }
      throw new ApiError(
        problema?.detail || `Error ${response.status} al conectar con la API`,
        response.status,
        problema?.codigo ?? null,
      );
    }
    // El reenvío se cansó de esperar (o la API está arrancando): la petición pudo haber llegado.
    if ([502, 503, 504].includes(response.status)) throw new ApiError(sinRespuesta(), response.status);
    const errorBody = await response.text();
    throw new ApiError(errorBody || `Error ${response.status} al conectar con la API`, response.status);
  }

  if (response.status === 204) return null as T;

  const contentType = response.headers.get('content-type') || '';
  try {
    // Cualquier variante JSON (application/json, application/*+json) se parsea como JSON.
    if (!contentType.includes('json')) return (await response.text()) as T;

    const cuerpo = await response.json();
    // La API avisa que esa clave ya estaba guardada: la pantalla no puede decir que acaba de crearlo.
    const repetido = response.headers.get('Idempotency-Replayed') === 'true'
      && cuerpo !== null && typeof cuerpo === 'object' && !Array.isArray(cuerpo);
    return (repetido ? { ...cuerpo, repetido } : cuerpo) as T;
  } catch (error) {
    // La conexión se cortó mientras llegaba la respuesta.
    if (error instanceof TypeError) throw new SinRespuestaError(sinRespuesta());
    throw error;
  }
}

// ---------------------------------------------------------------------------------------
// Cuerpos de las peticiones. Las respuestas se tipan de a poco: donde la forma todavía no está
// modelada se devuelve `unknown` y quien llama indica el tipo con apiRequest<T>().
// ---------------------------------------------------------------------------------------

export interface RegistroSocioRequest {
  nombres: string;
  apellidos: string;
  email: string;
  password: string;
  telefono?: string;
  sucursalId?: string;
  /** Solo socios: única por gimnasio, opcional. */
  cedula?: string;
}

/** HU-08: datos que recepción puede corregir de un socio ya registrado. */
export interface ActualizarSocioRequest {
  nombres: string;
  apellidos: string;
  email: string;
  telefono?: string | null;
  direccion?: string | null;
  sucursalId?: string | null;
  cedula?: string | null;
}

/** HU-08 CA3: quién editó al socio, cuándo y qué campos. */
export interface CambioSocio {
  fecha: string;
  actorEmail: string;
  campos: string[];
}

export interface FichaSocio {
  socio: {
    id: string;
    nombres: string;
    apellidos: string;
    email: string;
    telefono?: string | null;
    cedula?: string | null;
    direccion?: string | null;
    sucursal?: string | null;
    estadoAcceso?: string | null;
    fotoUrl?: string | null;
    entrenadorAsignadoId?: string | null;
    entrenadorAsignado?: string | null;
  };
  membresia: {
    tipo: string | null;
    fechaInicio: string | null;
    fechaVencimiento: string | null;
    diasRestantes: number;
  } | null;
  /** estado: decisión de acceso de esa entrada (null en entradas antiguas). */
  ultimasAsistencias: { id: string; fechaHora: string; estado?: string | null }[];
  /** Racha de asistencia del socio y las recompensas que ya alcanzó (por ejemplo, un descuento). */
  racha?: RachaRecepcion | null;
}

export interface RachaRecepcion {
  racha: number;
  fueHoy: boolean;
  mejorRacha: number;
  nivel: 'APAGADA' | 'ENCENDIDA' | 'EPICA' | 'LEGENDARIA';
  alcanzadas: RecompensaRachaRecepcion[];
  siguiente: { recompensa: RecompensaRachaRecepcion; alcanzada: boolean; diasFaltantes: number } | null;
  /** Días sin ir este mes desde que empezó la racha; con faltasPermitidasMes se pierde. */
  faltasMes: number;
  faltasPermitidasMes: number;
  /** Días de asistencia que le faltan para ganar la racha (se gana con una semana de ir). */
  diasParaEncender: number;
}

export interface RecompensaRachaRecepcion {
  id: string;
  dias: number;
  titulo: string;
  descripcion?: string | null;
  tipo: 'DESCUENTO' | 'PREMIO' | 'MENSAJE';
  porcentaje?: number | null;
  activa: boolean;
}

export interface RegistroPersonalRequest extends RegistroSocioRequest {
  rol: string;
  especialidad?: string;
  fotoUrl?: string | null;
}

export interface TipoMembresiaRequest {
  nombre: string;
  duracionDias: number;
  precio: number;
  /** Texto libre con los beneficios del plan. */
  beneficios?: string | null;
  /** Funciones de la app que abre el plan. */
  incluyeComidas?: boolean;
  incluyeFotoFisico?: boolean;
}

export interface MovimientoFinancieroRequest {
  concepto: string;
  monto: number;
  tipo: 'ingreso' | 'gasto';
  metodo?: string;
  categoria?: string;
  sucursalId?: string;
}

export const authApi = {
  loginGoogle: (credential: string, gimnasioSlug = authStorage.getGymSlug()) => {
    authStorage.setGymSlug(gimnasioSlug);
    return apiRequest<SesionUsuario>('/auth/google', {
      method: 'POST',
      skipAuth: true,
      body: JSON.stringify({ credential }),
    });
  },
  login: (email: string, password: string, gimnasioSlug = authStorage.getGymSlug()) => {
    authStorage.setGymSlug(gimnasioSlug);
    return apiRequest<SesionUsuario>('/auth/login', {
      method: 'POST',
      skipAuth: true,
      body: JSON.stringify({ email, password, gimnasioSlug }),
    });
  },
  /** La cuenta que administra la plataforma: no pertenece a ningún gimnasio, así que no lleva slug. */
  loginPlataforma: (email: string, password: string, codigo?: string) => apiRequest<SesionUsuario>('/auth/plataforma/login', {
    method: 'POST',
    skipAuth: true,
    body: JSON.stringify({ email, password, codigo }),
  }),
  solicitarRestablecimiento: (email: string, gimnasioSlug = authStorage.getGymSlug()) => {
    authStorage.setGymSlug(gimnasioSlug);
    return apiRequest('/auth/forgot-password', {
      method: 'POST',
      skipAuth: true,
      body: JSON.stringify({ email }),
    });
  },
  // El enlace del correo trae el gimnasio: el token solo existe dentro de ese gimnasio y el
  // navegador donde se abre el correo puede no haber entrado nunca (o haber entrado a otro).
  restablecerPassword: ({ token, password, gimnasioSlug }: { token: string; password: string; gimnasioSlug?: string | null }) => {
    if (gimnasioSlug) authStorage.setGymSlug(gimnasioSlug);
    return apiRequest('/auth/reset-password', {
      method: 'POST',
      skipAuth: true,
      body: JSON.stringify({ token, password }),
    });
  },
  logout: () => apiRequest('/auth/logout', { method: 'POST', skipAuth: true }),
  /** Confirma el correo de una cuenta nueva con el código de 6 dígitos; devuelve la sesión. */
  verificarCorreo: (email: string, codigo: string, gimnasioSlug = authStorage.getGymSlug()) => {
    authStorage.setGymSlug(gimnasioSlug);
    return apiRequest<SesionUsuario>('/auth/verificar-correo', {
      method: 'POST',
      skipAuth: true,
      body: JSON.stringify({ email, codigo }),
    });
  },
  reenviarCodigo: (email: string, gimnasioSlug = authStorage.getGymSlug()) => {
    authStorage.setGymSlug(gimnasioSlug);
    return apiRequest('/auth/reenviar-codigo', {
      method: 'POST',
      skipAuth: true,
      body: JSON.stringify({ email }),
    });
  },
  registerSocio: ({ nombres, apellidos, email, password, telefono, sucursalId, cedula }: RegistroSocioRequest) => apiRequest<{ verificacionPendiente?: boolean; email?: string }>('/auth/register', {
    method: 'POST',
    skipAuth: true,
    body: JSON.stringify({ nombres, apellidos, email, password, telefono, sucursalId, cedula }),
  }),
  /** Cambio de la propia contraseña; obligatorio en el primer inicio con clave temporal. */
  cambiarPassword: ({ passwordActual, passwordNueva }: { passwordActual: string; passwordNueva: string }) =>
    apiRequest<SesionUsuario>('/auth/cambiar-password', {
      method: 'POST',
      body: JSON.stringify({ passwordActual, passwordNueva }),
    }),
};

export const usuariosApi = {
  enviarEnlacePassword: (usuarioId: string) => apiRequest(`/usuarios/${usuarioId}/password-reset-link`, {
    method: 'POST',
  }),
  cambiarPassword: (usuarioId: string, password: string) => apiRequest(`/usuarios/${usuarioId}/password`, {
    method: 'PUT',
    body: JSON.stringify({ password }),
  }),
  /** HU-74: levanta la espera por intentos fallidos (solo administración). */
  desbloquear: (usuarioId: string) => apiRequest(`/usuarios/${usuarioId}/desbloquear`, { method: 'POST' }),
};

export const personalApi = {
  listar: () => apiRequest('/personal'),
  registrar: ({ nombres, apellidos, email, password, telefono, rol, especialidad, sucursalId, fotoUrl }: RegistroPersonalRequest) => apiRequest('/personal/registrar', {
    method: 'POST',
    body: JSON.stringify({ nombres, apellidos, email, password, telefono, rol, especialidad, sucursalId, fotoUrl }),
  }),
  actualizarPerfil: (perfil: Record<string, unknown>) => apiRequest('/personal/me', {
    method: 'PUT',
    body: JSON.stringify(perfil),
  }),
  actualizarRol: (usuarioId: string, rol: string) => apiRequest(`/personal/${usuarioId}/rol`, {
    method: 'PATCH',
    body: JSON.stringify({ rol }),
  }),
  actualizarSucursal: (usuarioId: string, sucursalId: string | null) => apiRequest(`/personal/${usuarioId}/sucursal`, {
    method: 'PATCH',
    body: JSON.stringify({ sucursalId }),
  }),
  /** Le da el puesto y el rol del que parte. Para quitárselo se le da un rol. */
  asignarPuesto: (usuarioId: string, puestoId: string) => apiRequest(`/personal/${usuarioId}/puesto`, {
    method: 'PATCH',
    body: JSON.stringify({ puestoId }),
  }),
  eliminar: (usuarioId: string) => apiRequest(`/personal/${usuarioId}`, { method: 'DELETE' }),
};

/** todo: no tiene puesto, así que puede todo lo de su rol. */
export interface MisPermisos { todo: boolean; puesto: string | null; permisos: string[] }
export interface PuestoRequest { nombre: string; rol: string; permisos: string[] }

/** Puestos: un rol al que se le quita lo que no toca. */
export const puestosApi = {
  mio: () => apiRequest<MisPermisos>('/puestos/mio', { ignoreSucursal: true }),
  listar: () => apiRequest('/puestos'),
  crear: (puesto: PuestoRequest) => apiRequest('/puestos', { method: 'POST', body: JSON.stringify(puesto) }),
  cambiar: (id: string, puesto: PuestoRequest) => apiRequest(`/puestos/${encodeURIComponent(id)}`, { method: 'PUT', body: JSON.stringify(puesto) }),
  quitar: (id: string) => apiRequest(`/puestos/${encodeURIComponent(id)}`, { method: 'DELETE' }),
};

/** Quién cambió qué. `antesDe` es el id del último que ya se ve. */
export const historialApi = {
  buscar: (filtros: { desde?: string; hasta?: string; texto?: string; antesDe?: number }) => {
    const datos = Object.entries(filtros).filter(([, valor]) => valor).map(([campo, valor]) => [campo, String(valor)]);
    return apiRequest(`/historial?${new URLSearchParams(datos)}`);
  },
};

/** Claves de puertas y de otros sistemas. La clave solo viene al crearla. */
export const clavesApi = {
  listar: () => apiRequest('/claves'),
  crear: (clave: { tipo: 'PUERTA' | 'SISTEMA'; nombre: string; sucursalId: string | null; todasLasSucursales: boolean }) => apiRequest('/claves', {
    method: 'POST',
    body: JSON.stringify(clave),
  }),
  quitar: (id: string) => apiRequest(`/claves/${encodeURIComponent(id)}`, { method: 'DELETE' }),
};

export type CobroFiscal = { pagoId: string } | { ventaId: string };

export const fiscalApi = {
  activa: () => apiRequest<{ activa: boolean }>('/fiscal/activa', { ignoreSucursal: true }),
  datos: () => apiRequest('/fiscal/datos'),
  guardarDatos: (datos: Record<string, unknown>) => apiRequest('/fiscal/datos', { method: 'PUT', body: JSON.stringify(datos) }),
  guardarSerie: (sucursalId: string, serie: Record<string, unknown>) => apiRequest(`/fiscal/series/${encodeURIComponent(sucursalId)}`, {
    method: 'PUT',
    body: JSON.stringify(serie),
  }),
  /** Si se puede facturar un cobro, a nombre de quién, y la factura si ya la tiene. */
  cobro: (cobro: CobroFiscal) => apiRequest(`/fiscal/cobro?${new URLSearchParams(cobro)}`),
  /** Pedirla dos veces devuelve la misma. */
  emitir: (datos: CobroFiscal & { cliente: string; clienteIdentificacion: string }) => apiRequest('/fiscal/facturas', { method: 'POST', body: JSON.stringify(datos) }),
  facturas: (desde: string, hasta: string) => apiRequest(`/fiscal/facturas?${new URLSearchParams({ desde, hasta })}`),
  anular: (id: string, motivo: string) => anular(`/fiscal/facturas/${encodeURIComponent(id)}`, motivo),
};

export const sociosApi = {
  listar: (options: ApiRequestOptions = {}) => apiRequest('/socios', options),
  estado: (socioId: string) => apiRequest(`/socios/estado/${socioId}`),
  actualizar: (socioId: string, { nombres, apellidos, email, telefono, direccion, cedula }: ActualizarSocioRequest) => apiRequest(`/socios/${socioId}`, {
    method: 'PUT',
    body: JSON.stringify({ nombres, apellidos, email, telefono, direccion, cedula }),
  }),
  cambios: (socioId: string) => apiRequest<CambioSocio[]>(`/socios/${socioId}/cambios`),
  /** HU-07: datos, membresía vigente y últimas asistencias (recepción: solo su sucursal). */
  ficha: (socioId: string) => apiRequest<FichaSocio>(`/socios/${socioId}/ficha`),
  /** Por vencer, vencidos y los que dejaron de venir. */
  seguimiento: () => apiRequest('/socios/seguimiento'),
  congelar: (socioId: string, pausa: { hasta: string; motivo: string | null }) => apiRequest<FichaSocio>(`/socios/${socioId}/congelar`, { method: 'POST', body: JSON.stringify(pausa) }),
  reanudar: (socioId: string) => apiRequest<FichaSocio>(`/socios/${socioId}/reanudar`, { method: 'POST' }),
  asignarEntrenador: (socioId: string, entrenadorId: string | null) =>
    apiRequest(`/socios/${socioId}/entrenador`, {
      method: 'PUT',
      body: JSON.stringify({ entrenadorId }),
    }),
  registrar: ({ nombres, apellidos, email, password, telefono, sucursalId, cedula }: RegistroSocioRequest) => authApi.registerSocio({
    nombres,
    apellidos,
    email,
    password,
    telefono,
    sucursalId,
    cedula,
  }),
};

export const catalogoApi = {
  ejercicios: () => apiRequest('/catalogo/ejercicios'),
  gruposMusculares: () => apiRequest('/catalogo/grupos-musculares'),
};

export const rutinasApi = {
  actualizarImagen: (id: string, imagenUrl: string) => apiRequest(`/rutinas/${id}/imagen`, {
    method: 'PATCH', body: JSON.stringify({ imagenUrl }),
  }),
  listar: () => apiRequest('/rutinas'),
  quitar: (id: string) => apiRequest(`/rutinas/${id}`, { method: 'DELETE' }),
  crear: (rutina: Record<string, unknown>, clave?: string) => apiRequest('/rutinas', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify(rutina),
  }),
  crearGlobal: (rutina: Record<string, unknown>, clave?: string) => apiRequest('/rutinas/global', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify({ ...rutina, esGlobal: true, idSocio: null }),
  }),
};

export const membresiasApi = {
  tipos: () => apiRequest<TipoMembresia[]>('/membresias/tipos'),
  actualizarImagen: (id: number, imagenUrl: string) => apiRequest<TipoMembresia>(`/membresias/tipos/${id}/imagen`, {
    method: 'PATCH',
    body: JSON.stringify({ imagenUrl }),
  }),
  crearTipo: ({ nombre, duracionDias, precio, beneficios, incluyeComidas, incluyeFotoFisico }: TipoMembresiaRequest) => apiRequest<TipoMembresia>('/membresias/tipos', {
    method: 'POST',
    body: JSON.stringify({ nombre, duracionDias, precio, beneficios, incluyeComidas, incluyeFotoFisico }),
  }),
  actualizarTipo: (id: number, { nombre, duracionDias, precio, beneficios, incluyeComidas, incluyeFotoFisico }: TipoMembresiaRequest) => apiRequest<TipoMembresia>(`/membresias/tipos/${id}`, {
    method: 'PUT',
    body: JSON.stringify({ nombre, duracionDias, precio, beneficios, incluyeComidas, incluyeFotoFisico }),
  }),
  eliminarTipo: (id: number) => apiRequest(`/membresias/tipos/${id}`, { method: 'DELETE' }),
  comprar: ({ tipoMembresiaId, metodoPago }: { tipoMembresiaId: number; metodoPago: string }) => apiRequest('/membresias/comprar', {
    method: 'POST',
    body: JSON.stringify({ tipoMembresiaId, metodoPago }),
  }),
};

/** Recompensa por racha de asistencia (opcional): "15 días seguidos: 10 % en tu mensualidad". */
export interface RecompensaRacha {
  id: string;
  dias: number;
  titulo: string;
  descripcion?: string | null;
  tipo: 'DESCUENTO' | 'PREMIO' | 'MENSAJE';
  porcentaje?: number | null;
  activa: boolean;
}

export type RecompensaRachaRequest = Omit<RecompensaRacha, 'id'>;

export const rachasApi = {
  recompensas: () => apiRequest<RecompensaRacha[]>('/rachas/recompensas'),
  crear: (datos: RecompensaRachaRequest) => apiRequest<RecompensaRacha>('/rachas/recompensas', {
    method: 'POST',
    body: JSON.stringify(datos),
  }),
  actualizar: (id: string, datos: RecompensaRachaRequest) => apiRequest<RecompensaRacha>(`/rachas/recompensas/${id}`, {
    method: 'PUT',
    body: JSON.stringify(datos),
  }),
  eliminar: (id: string) => apiRequest(`/rachas/recompensas/${id}`, { method: 'DELETE' }),
};

/** Horario general del gimnasio. Horas en 24 h («06:00»), meses «2026-12», días LU..DO. */
export interface HorarioGeneral {
  diasSemana: string[];
  apertura: string;
  cierre: string;
  meses: string[];
}

/** Cómo queda un día del calendario (el día especial manda sobre el horario general). */
export interface DiaHorario {
  fecha: string;
  estado: 'ABIERTO' | 'CERRADO' | 'SIN_HORARIO';
  apertura?: string | null;
  cierre?: string | null;
  nota?: string | null;
  especial: boolean;
}

export interface HorarioResponse {
  general: HorarioGeneral | null;
  dias: DiaHorario[];
}

export interface DiaEspecialRequest {
  cerrado: boolean;
  apertura?: string | null;
  cierre?: string | null;
  nota?: string | null;
}

export const horarioApi = {
  /** Cómo queda cada día del rango (máximo 400 días). */
  consultar: (desde: string, hasta: string) =>
    apiRequest<HorarioResponse>(`/horario?desde=${encodeURIComponent(desde)}&hasta=${encodeURIComponent(hasta)}`),
  guardarGeneral: (datos: HorarioGeneral) => apiRequest<HorarioGeneral>('/horario/general', {
    method: 'PUT',
    body: JSON.stringify(datos),
  }),
  guardarDia: (fecha: string, datos: DiaEspecialRequest) => apiRequest<DiaHorario>(`/horario/dias/${fecha}`, {
    method: 'PUT',
    body: JSON.stringify(datos),
  }),
  /** Quita lo especial de ese día: vuelve al horario general. */
  quitarDia: (fecha: string) => apiRequest(`/horario/dias/${fecha}`, { method: 'DELETE' }),
};

const anular = (ruta: string, motivo: string, clave?: string) => apiRequest(`${ruta}/anular`, {
  method: 'POST',
  headers: conClave(clave),
  body: JSON.stringify({ motivo }),
});

export const pagosApi = {
  renovar: ({ idSocio, idTipoMembresia, metodoPago }: { idSocio: string; idTipoMembresia: number; metodoPago: string }, clave?: string) => apiRequest('/pagos/renovar', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify({ idSocio, idTipoMembresia, metodoPago }),
  }),
  confirmar: (idPago: string) => apiRequest(`/pagos/${encodeURIComponent(idPago)}/confirmar`, {
    method: 'POST',
  }),
  anular: (idPago: string, motivo: string, clave?: string) => anular(`/pagos/${encodeURIComponent(idPago)}`, motivo, clave),
};

export const asistenciasApi = {
  checkIn: (idSocio: string) => apiRequest('/asistencias/check-in', {
    method: 'POST',
    body: JSON.stringify({ idSocio }),
  }),
  qrValidacion: () => apiRequest('/asistencias/qr-validacion'),
  estadoQrValidacionPorToken: (token: string) => apiRequest('/asistencias/qr-validacion/estado', {
    method: 'POST',
    body: JSON.stringify({ token }),
  }),
  historialSocio: (socioId: string) => apiRequest(`/asistencias/socio/${socioId}`),
};

export const reportesApi = {
  resumen: () => apiRequest('/reportes/resumen'),
  /** Inicio del administrador: el mes en curso, rendimiento y pendientes. */
  inicio: () => apiRequest('/reportes/inicio'),
  generar: (tipo: string) => apiRequest('/reportes/generar', {
    method: 'POST',
    body: JSON.stringify({ tipo }),
  }),
};

export const inventarioApi = {
  listar: () => apiRequest('/inventario'),
  crear: (producto: Record<string, unknown>) => apiRequest('/inventario', {
    method: 'POST',
    body: JSON.stringify(producto),
  }),
  actualizar: (id: string, producto: Record<string, unknown>) => apiRequest(`/inventario/${id}`, {
    method: 'PUT',
    body: JSON.stringify(producto),
  }),
  eliminar: (id: string) => apiRequest(`/inventario/${id}`, { method: 'DELETE' }),
};

export const ventasApi = {
  listarProductos: () => apiRequest('/ventas/productos'),
  venderProducto: (venta: Record<string, unknown>, clave?: string) => apiRequest('/ventas/productos', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify(venta),
  }),
  anular: (id: string, motivo: string, clave?: string) => anular(`/ventas/productos/${encodeURIComponent(id)}`, motivo, clave),
  facturaProducto: (id: string) => apiRequest(`/ventas/productos/${id}`),
  buscarPedido: (codigo: string) => apiRequest(`/ventas/productos/pedido/${encodeURIComponent(codigo.trim())}`),
  confirmarPedido: (codigo: string, datos: { montoRecibido?: number | null; referenciaPago?: string | null } = {}, clave?: string) =>
    apiRequest(`/ventas/productos/pedido/${encodeURIComponent(codigo.trim())}/confirmar`, {
      method: 'POST',
      headers: conClave(clave),
      body: JSON.stringify(datos),
    }),
  cancelarPedido: (codigo: string) => apiRequest(`/ventas/productos/pedido/${encodeURIComponent(codigo.trim())}/cancelar`, {
    method: 'POST',
  }),
};

/** Lo que se manda al crear o editar: los días van como lista (LU..DO); la API responde «LU,MA». */
type SucursalPeticion = Partial<Omit<Sucursal, 'diasAtencion'>> & { diasAtencion?: string[] };

export const sucursalesApi = {
  listar: () => apiRequest<Sucursal[]>('/sucursales'),
  /** Público (sin sesión): solo id y nombre, para el formulario de registro. */
  listarDisponibles: (slug = authStorage.getGymSlug()) => apiRequest<SucursalDisponible[]>('/sucursales/disponibles', {
    skipAuth: true,
    headers: { 'X-Gimnasio-Slug': slug },
  }),
  crear: (sucursal: SucursalPeticion) => apiRequest<Sucursal>('/sucursales', {
    method: 'POST',
    body: JSON.stringify(sucursal),
  }),
  actualizar: (id: string, sucursal: SucursalPeticion) => apiRequest<Sucursal>(`/sucursales/${id}`, {
    method: 'PUT',
    body: JSON.stringify(sucursal),
  }),
  eliminar: (id: string) => apiRequest(`/sucursales/${id}`, { method: 'DELETE' }),
  /** Marca esta sucursal como principal; la anterior deja de serlo. */
  marcarPrincipal: (id: string) => apiRequest<Sucursal>(`/sucursales/${id}/principal`, { method: 'PATCH' }),
};

/** Lo que cualquiera ve de un gimnasio en /g/:slug, sin iniciar sesión. `horario` es null si no lo puso. */
export interface GimnasioPublico {
  planes: { nombre: string; precio: number; duracionDias: number }[];
  horario: {
    hoy: string;
    abierto: boolean;
    /** De lunes a domingo; las horas van en 24 h y solo si abre. */
    semana: { fecha: string; estado: 'ABIERTO' | 'CERRADO' | 'SIN_HORARIO'; apertura: string | null; cierre: string | null }[];
  } | null;
  sucursales: { nombre: string; direccion: string; telefono: string | null }[];
  /** Lo que el gimnasio cambió de su página; null si no la ha editado. Las fotos van aparte. */
  pagina: {
    estilo: EstiloPagina;
    titulo: string;
    descripcion: string;
    whatsapp: string;
    facebook: string;
    instagram: string;
    mapa: string;
    contacto: boolean;
    conFoto: boolean;
    /** Los nombres de las fotos, en el orden de `FotosGimnasio.galeria`. */
    galeria: string[];
  } | null;
}

export type EstiloPagina = 'DISCO' | 'FOTO' | 'RECEPCION';

export interface FotosGimnasio {
  principal: string | null;
  galeria: string[];
}

export const gimnasioPublicoApi = {
  obtenerDe: (slug: string) => apiRequest<GimnasioPublico>('/gimnasio-publico', {
    skipAuth: true,
    headers: { 'X-Gimnasio-Slug': slug },
  }),
  fotosDe: (slug: string) => apiRequest<FotosGimnasio>('/gimnasio-publico/fotos', {
    skipAuth: true,
    headers: { 'X-Gimnasio-Slug': slug },
  }),
};

/** La página pública como la edita el administrador. Un texto vacío deja el de siempre. */
export interface PaginaGimnasio {
  estilo: EstiloPagina;
  titulo: string;
  descripcion: string;
  whatsapp: string;
  facebook: string;
  instagram: string;
  mapa: string;
  mostrar: Record<'planes' | 'horario' | 'sucursales' | 'galeria' | 'contacto', boolean>;
  planesOcultos: number[];
  fotoPrincipal: string | null;
  galeria: { nombre: string; imagen: string }[];
}

export interface PaginaEditable extends Pick<GimnasioPublico, 'horario' | 'sucursales'> {
  slug: string;
  /** null si nunca la editó. */
  pagina: PaginaGimnasio | null;
  /** Todos, también los escondidos. */
  planes: { id: number; nombre: string; precio: number; duracionDias: number }[];
}

export const paginaGimnasioApi = {
  obtener: () => apiRequest<PaginaEditable>('/pagina-gimnasio'),
  publicar: (pagina: PaginaGimnasio) => apiRequest('/pagina-gimnasio', { method: 'PUT', body: JSON.stringify(pagina) }),
};

/** Un gimnasio visto desde la plataforma: solo cifras. Las fechas llegan en UTC. */
export interface GimnasioPlataforma {
  id: string;
  nombre: string;
  slug: string;
  moneda: 'NIO' | 'USD';
  activo: boolean;
  fechaAlta: string | null;
  sucursales: number;
  sociosRegistrados: number;
  sociosConAccesoHoy: number;
  /** Último pago confirmado o asistencia; null si todavía no hay. */
  ultimaActividad: string | null;
  suscripcion: SuscripcionResumen;
  /** Nombre del plan; null si no tiene. */
  plan: string | null;
  planId: string | null;
  /** El número de cliente, para nombrarlo por teléfono o en un recibo. */
  numero: number;
  administradores: AdministradorGimnasio[];
}

/** Contrato en docs/plan-suscripciones.md. Las fechas de cobro son días («2027-03-15»), sin hora. */
export interface SuscripcionResumen {
  estado: 'SIN_COBRO' | 'PRUEBA' | 'AL_DIA' | 'POR_VENCER' | 'VENCIDO' | 'SUSPENDIDO_POR_PAGO';
  enPrueba: boolean;
  proximoCobro: string | null;
  diasRestantes: number | null;
  total: number;
  monedaCobro: 'NIO' | 'USD';
  porDarDeBaja: boolean;
}

export interface ExtraSuscripcion { nombre: string; monto: number }

export interface SuscripcionDetalle extends SuscripcionResumen {
  modalidad: 'SIN_COBRO' | 'PRUEBA' | 'COBRO';
  precioBase: number;
  extras: ExtraSuscripcion[];
  seSuspendeEl: string | null;
  suspendidoDesde: string | null;
  /** Precio base más extras; `total` es eso menos el descuento. */
  subtotal: number;
  descuento: DescuentoAplicado | null;
}

export type TipoDescuento = 'PORCENTAJE' | 'MONTO';

export interface DescuentoAplicado {
  /** null si es especial, o si la promoción ya se eliminó. */
  promocionId: string | null;
  nombre: string;
  tipo: TipoDescuento;
  valor: number;
  /** Lo que rebaja al mes. */
  monto: number;
  /** null: mientras sea cliente. */
  hasta: string | null;
}

/** Con `promocionId` sale de la promoción; sin él, es uno especial. */
export type DescuentoRequest = { promocionId: string } | { nombre: string; tipo: TipoDescuento; valor: number; meses: number | null };

export interface PromocionRequest {
  nombre: string;
  tipo: TipoDescuento;
  valor: number;
  /** Solo si descuenta un monto. */
  moneda: 'NIO' | 'USD' | null;
  meses: number | null;
  /** null: para cualquier plan. */
  planId: string | null;
  empiezaEl: string | null;
  terminaEl: string | null;
  publica: boolean;
  activa: boolean;
}

export interface Promocion extends PromocionRequest {
  id: string;
  plan: string | null;
  gimnasios: number;
}

/** Lo que la página principal enseña a cualquiera. */
export interface Producto {
  contacto: { correo: string | null; whatsapp: string | null };
  planes: PlanPublico[];
  politicaReembolso: { texto: string; cambiadaEl: string } | null;
}

export interface PlanPublico extends Omit<PlanPlataformaRequest, 'activo' | 'publico' | 'aplicarPrecio'> {
  id: string;
  /** `precio`: lo que queda pagando al mes con ella. */
  promocion: { nombre: string; tipo: TipoDescuento; valor: number; meses: number | null; terminaEl: string | null; precio: number } | null;
}

export interface AjustesProductoRequest {
  correo: string | null;
  whatsapp: string | null;
  politicaReembolso: string | null;
  politicaPublicada: boolean;
}

export interface AjustesProducto extends AjustesProductoRequest {
  politicaCambiadaEl: string | null;
  actualizadoPor: string | null;
  actualizadoEn: string | null;
}

export type ModuloPlan = 'TIENDA' | 'FINANZAS' | 'REPORTES' | 'RUTINAS' | 'PAGINA' | 'COMIDAS_IA';

/** Los máximos en null son «sin límite». */
export interface PlanPlataformaRequest {
  nombre: string;
  descripcion: string | null;
  precio: number;
  moneda: 'NIO' | 'USD';
  maxSucursales: number | null;
  maxPersonal: number | null;
  maxSocios: number | null;
  modulos: ModuloPlan[];
  /** false: ya no se ofrece, pero quien lo tiene lo conserva. */
  activo: boolean;
  /** Se ve en la página principal. */
  publico: boolean;
  /** Al editar: cambia también el precio de los gimnasios que pagan el del plan. */
  aplicarPrecio?: boolean;
}

export interface PlanPlataforma extends Omit<PlanPlataformaRequest, 'aplicarPrecio'> {
  id: string;
  /** Cuántos lo tienen. */
  gimnasios: number;
}

/** `maximo` ya suma lo adicional; null es sin límite. */
export interface CupoPlan { usados: number; maximo: number | null; adicionales: number }

export interface PlanDelGimnasio {
  id: string | null;
  nombre: string | null;
  sucursales: CupoPlan;
  personal: CupoPlan;
  /** Socios con membresía vigente, no los registrados. */
  socios: CupoPlan;
  modulos: ModuloPlan[];
  modulosAdicionales: ModuloPlan[];
}

/** Sin plan basta con `{ planId: null }`. */
export interface AsignarPlanRequest {
  planId: string | null;
  sucursalesAdicionales?: number;
  personalAdicional?: number;
  sociosAdicionales?: number;
  modulosAdicionales?: ModuloPlan[];
  usarPrecioDelPlan?: boolean;
}

export interface MiPlan {
  plan: PlanDelGimnasio;
  estado: SuscripcionResumen['estado'];
  enPrueba: boolean;
  venceEl: string | null;
  diasRestantes: number | null;
}

export interface PagoSuscripcion {
  id: string;
  fecha: string;
  monto: number;
  moneda: 'NIO' | 'USD';
  metodo: string;
  meses: number;
  nota: string | null;
  registradoPor: string;
  registradoEn: string;
  anulado: boolean;
  anuladoPor: string | null;
  anuladoEn: string | null;
  anuladoMotivo: string | null;
  reembolsos: Reembolso[];
}

/** Dinero devuelto de un pago que sí se hizo. */
export interface Reembolso {
  id: string;
  fecha: string;
  monto: number;
  metodo: string;
  motivo: string;
  /** Los meses de servicio que se le quitaron. */
  meses: number;
  registradoPor: string;
  registradoEn: string;
  anulado: boolean;
  anuladoPor: string | null;
  anuladoEn: string | null;
  anuladoMotivo: string | null;
}

export interface GimnasioPlataformaDetalle extends Omit<GimnasioPlataforma, 'suscripcion' | 'plan' | 'planId' | 'administradores'> {
  correo: string | null;
  telefono: string | null;
  sociosNuevosPorMes: { mes: string; cantidad: number }[];
  suscripcion: SuscripcionDetalle;
  plan: PlanDelGimnasio;
  pagos: PagoSuscripcion[];
  historial: { tipo: string; autor: string | null; fecha: string; detalle: string | null }[];
}

export interface ResumenPlataforma {
  gimnasiosActivos: number;
  sociosConAcceso: number;
  ingresoMensualEsperado: { moneda: 'NIO' | 'USD'; total: number }[];
  cobrosPorVencer: number;
  cobrosVencidos: number;
  suspendidosPorPago: number;
  porDarDeBaja: number;
}

export interface AvisoSuscripcion {
  avisar: boolean;
  estado: string | null;
  enPrueba: boolean | null;
  venceEl: string | null;
  diasRestantes: number | null;
  seSuspendeEl: string | null;
}

export interface AdministradorGimnasio {
  id: string;
  nombre: string;
  correo: string;
}

export interface RegistroGimnasioRequest {
  nombreComercial: string;
  correo: string;
  telefono: string;
  slug: string;
  planId?: string;
  administrador: {
    nombres: string;
    apellidos: string;
    correo: string;
    telefono?: string;
  };
  sucursalPrincipal: {
    nombre: string;
    ubicacion: string;
    telefono?: string;
    capacidad: number;
    horarioApertura: string;
    horarioCierre: string;
    /** Días que abre (LU..DO). */
    diasAtencion?: string[];
  };
}

export interface RegistroGimnasioResponse {
  gimnasioId: string;
  nombreComercial: string;
  slug: string;
  correoAdministrador: string;
  administradorId: string;
  sucursalPrincipalId: string;
  /** De un solo uso: con él, el administrador elige su contraseña. */
  enlaceAcceso: string;
  enlaceVence: string;
}

const GIMNASIOS_PLATAFORMA = '/plataforma/gimnasios';
const PLANES_PLATAFORMA = '/plataforma/planes';
const PROMOCIONES = '/plataforma/promociones';
const PRODUCTO_PLATAFORMA = '/plataforma/producto';

const cambiarSuscripcion = <T>(id: string, method: 'POST' | 'PUT', ruta: string, datos: object) =>
  apiRequest<T>(`${GIMNASIOS_PLATAFORMA}/${id}/suscripcion/${ruta}`, { method, ignoreSucursal: true, body: JSON.stringify(datos) });

/** Solo para la cuenta de plataforma. */
const SISTEMA = '/plataforma/sistema';
const SEGUNDO_FACTOR = '/plataforma/segundo-factor';
const cambiarSegundoFactor = <T>(accion: string, datos: { password?: string; codigo?: string }) =>
  apiRequest<T>(`${SEGUNDO_FACTOR}/${accion}`, { method: 'POST', ignoreSucursal: true, body: JSON.stringify(datos) });

interface EstadoSistema {
  correo: { configurado: boolean; proveedor: string; pendientes: number; fallidos: number; ultimoError: string | null };
  ultimoRespaldo: string | null;
  incidentes: { id: string; origen: string; mensaje: string; excepcion: string | null; veces: number; primeraVez: string; ultimaVez: string }[];
}

export const plataformaApi = {
  listar: () => apiRequest<GimnasioPlataforma[]>(GIMNASIOS_PLATAFORMA, { ignoreSucursal: true }),
  /** HU-01: da de alta un gimnasio con su administrador y su sucursal principal. */
  registrar: (datos: RegistroGimnasioRequest) => apiRequest<RegistroGimnasioResponse>(GIMNASIOS_PLATAFORMA, {
    method: 'POST',
    ignoreSucursal: true,
    body: JSON.stringify(datos),
  }),
  cambiarEstado: (id: string, activo: boolean) => apiRequest<{ id: string; activo: boolean }>(
    `${GIMNASIOS_PLATAFORMA}/${id}/estado`,
    { method: 'PATCH', ignoreSucursal: true, body: JSON.stringify({ activo }) },
  ),
  cambiarMoneda: (id: string, moneda: 'NIO' | 'USD') => apiRequest<{ id: string; moneda: 'NIO' | 'USD' }>(
    `${GIMNASIOS_PLATAFORMA}/${id}/moneda`,
    { method: 'PUT', ignoreSucursal: true, body: JSON.stringify({ moneda }) },
  ),
  administradores: (id: string) => apiRequest<AdministradorGimnasio[]>(
    `${GIMNASIOS_PLATAFORMA}/${id}/administradores`,
    { ignoreSucursal: true },
  ),
  /** Enlace de un solo uso para un administrador. Cierra sus sesiones y anula el enlace anterior. */
  enlaceAcceso: (id: string, usuarioId: string) => apiRequest<{ enlace: string; vence: string }>(
    `${GIMNASIOS_PLATAFORMA}/${id}/administradores/${usuarioId}/enlace-acceso`,
    { method: 'POST', ignoreSucursal: true },
  ),
  resumen: () => apiRequest<ResumenPlataforma>('/plataforma/resumen', { ignoreSucursal: true }),
  detalle: (id: string) => apiRequest<GimnasioPlataformaDetalle>(`${GIMNASIOS_PLATAFORMA}/${id}`, { ignoreSucursal: true }),
  planes: () => apiRequest<PlanPlataforma[]>(PLANES_PLATAFORMA, { ignoreSucursal: true }),
  crearPlan: (datos: PlanPlataformaRequest) => apiRequest<PlanPlataforma>(PLANES_PLATAFORMA, {
    method: 'POST', ignoreSucursal: true, body: JSON.stringify(datos),
  }),
  editarPlan: (id: string, datos: PlanPlataformaRequest) => apiRequest<PlanPlataforma>(`${PLANES_PLATAFORMA}/${id}`, {
    method: 'PUT', ignoreSucursal: true, body: JSON.stringify(datos),
  }),
  eliminarPlan: (id: string) => apiRequest<null>(`${PLANES_PLATAFORMA}/${id}`, { method: 'DELETE', ignoreSucursal: true }),
  cambiarPlan: (id: string, datos: AsignarPlanRequest) => cambiarSuscripcion<PlanDelGimnasio>(id, 'PUT', 'plan', datos),
  cambiarPrecio: (id: string, datos: { precioBase: number; monedaCobro: 'NIO' | 'USD'; extras: ExtraSuscripcion[] }) =>
    cambiarSuscripcion<SuscripcionDetalle>(id, 'PUT', 'precio', datos),
  cambiarVigencia: (id: string, datos: { modalidad: SuscripcionDetalle['modalidad']; venceEl?: string; confirmarSuspension?: boolean }) =>
    cambiarSuscripcion<SuscripcionDetalle>(id, 'PUT', 'vigencia', datos),
  /** `clave`: la misma en cada reintento, para que un doble clic no sume dos veces. */
  darDias: (id: string, datos: { clave: string; dias: number; nota?: string }) =>
    cambiarSuscripcion<SuscripcionDetalle>(id, 'POST', 'dias', datos),
  registrarPago: (id: string, datos: { clave: string; fecha: string; monto: number; metodo: string; meses: number; nota?: string }) =>
    cambiarSuscripcion<{ pago: PagoSuscripcion; suscripcion: SuscripcionDetalle }>(id, 'POST', 'pagos', datos),
  anularPago: (id: string, pagoId: string, datos: { motivo: string; confirmarSuspension?: boolean }) =>
    cambiarSuscripcion<{ pago: PagoSuscripcion; suscripcion: SuscripcionDetalle }>(id, 'POST', `pagos/${pagoId}/anular`, datos),
  reembolsar: (
    id: string,
    pagoId: string,
    datos: { clave: string; fecha: string; monto: number; metodo: string; motivo: string; meses: number; confirmarSuspension?: boolean },
  ) => cambiarSuscripcion<{ pago: PagoSuscripcion; suscripcion: SuscripcionDetalle }>(id, 'POST', `pagos/${pagoId}/reembolsos`, datos),
  anularReembolso: (id: string, pagoId: string, reembolsoId: string, datos: { motivo: string }) =>
    cambiarSuscripcion<{ pago: PagoSuscripcion; suscripcion: SuscripcionDetalle }>(id, 'POST', `pagos/${pagoId}/reembolsos/${reembolsoId}/anular`, datos),
  ponerDescuento: (id: string, datos: DescuentoRequest) => cambiarSuscripcion<SuscripcionDetalle>(id, 'PUT', 'descuento', datos),
  quitarDescuento: (id: string) =>
    apiRequest<SuscripcionDetalle>(`${GIMNASIOS_PLATAFORMA}/${id}/suscripcion/descuento`, { method: 'DELETE', ignoreSucursal: true }),
  promociones: () => apiRequest<Promocion[]>(PROMOCIONES, { ignoreSucursal: true }),
  crearPromocion: (datos: PromocionRequest) => apiRequest<Promocion>(PROMOCIONES, { method: 'POST', ignoreSucursal: true, body: JSON.stringify(datos) }),
  editarPromocion: (id: string, datos: PromocionRequest) => apiRequest<Promocion>(`${PROMOCIONES}/${id}`, {
    method: 'PUT', ignoreSucursal: true, body: JSON.stringify(datos),
  }),
  eliminarPromocion: (id: string) => apiRequest<null>(`${PROMOCIONES}/${id}`, { method: 'DELETE', ignoreSucursal: true }),
  producto: () => apiRequest<AjustesProducto>(PRODUCTO_PLATAFORMA, { ignoreSucursal: true }),
  guardarProducto: (datos: AjustesProductoRequest) => apiRequest<AjustesProducto>(PRODUCTO_PLATAFORMA, {
    method: 'PUT', ignoreSucursal: true, body: JSON.stringify(datos),
  }),
  sistema: () => apiRequest<EstadoSistema>(SISTEMA, { ignoreSucursal: true }),
  resolverIncidente: (id: string) => apiRequest<EstadoSistema>(`${SISTEMA}/incidentes/${id}/resolver`, { method: 'POST', ignoreSucursal: true }),
  quitarCorreosFallidos: () => apiRequest<EstadoSistema>(`${SISTEMA}/correos-fallidos`, { method: 'DELETE', ignoreSucursal: true }),
  segundoFactor: () => apiRequest<{ activo: boolean; codigosRestantes: number }>(SEGUNDO_FACTOR, { ignoreSucursal: true }),
  iniciarSegundoFactor: (password: string) => cambiarSegundoFactor<{ secreto: string; uri: string }>('iniciar', { password }),
  activarSegundoFactor: (codigo: string) => cambiarSegundoFactor<{ codigos: string[] }>('activar', { codigo }),
  desactivarSegundoFactor: (password: string, codigo: string) =>
    cambiarSegundoFactor<{ activo: boolean; codigosRestantes: number }>('desactivar', { password, codigo }),
};

/** Lo que ve cualquiera, sin sesión: planes, contacto y política de reembolso. */
export const productoApi = {
  publico: () => apiRequest<Producto>('/producto', { skipAuth: true, ignoreSucursal: true }),
};

/** Lo que el dueño del gimnasio ve de su propia suscripción. */
export const suscripcionApi = {
  aviso: () => apiRequest<AvisoSuscripcion>('/suscripcion/aviso', { ignoreSucursal: true }),
  plan: () => apiRequest<MiPlan>('/suscripcion/plan', { ignoreSucursal: true }),
  modulos: () => apiRequest<{ modulos: ModuloPlan[] }>('/suscripcion/modulos', { ignoreSucursal: true }),
};

export const finanzasApi = {
  listar: () => apiRequest('/finanzas'),
  /** Lo que puede estar mal contado: movimientos sin sucursal y membresías anotadas a mano. */
  avisos: () => apiRequest('/finanzas/avisos'),
  anular: (id: string, motivo: string, clave?: string) => anular(`/finanzas/${encodeURIComponent(id)}`, motivo, clave),
  crear: (movimiento: MovimientoFinancieroRequest, clave?: string) => apiRequest('/finanzas', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify(movimiento),
  }),
};

const deSucursal = (sucursalId?: string) => (sucursalId ? `?sucursalId=${encodeURIComponent(sucursalId)}` : '');

export interface FilaSocio {
  nombres?: string; apellidos?: string; cedula?: string; correo?: string; telefono?: string; sucursal?: string; plan?: string; vence?: string;
}

/** Pasar los socios desde un Excel. */
export const importacionesApi = {
  listar: () => apiRequest('/socios/importaciones'),
  /** Qué pasaría con el archivo, sin guardar nada. */
  revisar: (datos: { archivo: string; filas: FilaSocio[] }) => apiRequest('/socios/importaciones/revisar', { method: 'POST', body: JSON.stringify(datos) }),
  importar: (datos: { archivo: string; filas: FilaSocio[] }, clave?: string) => apiRequest('/socios/importaciones', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify(datos),
  }),
  deshacer: (id: string) => apiRequest(`/socios/importaciones/${encodeURIComponent(id)}/deshacer`, { method: 'POST' }),
  invitar: (id: string) => apiRequest(`/socios/importaciones/${encodeURIComponent(id)}/invitar`, { method: 'POST' }),
};

export interface ClaseRequest {
  nombre: string; descripcion: string | null; instructor: string | null; sucursalId: string;
  diaSemana: number; hora: string; minutos: number; cupo: number;
}

/** Clases que se repiten cada semana, y quién apartó lugar en cada día. */
export const clasesApi = {
  semana: () => apiRequest('/clases'),
  crear: (clase: ClaseRequest, clave?: string) => apiRequest('/clases', { method: 'POST', headers: conClave(clave), body: JSON.stringify(clase) }),
  cambiar: (id: string, clase: ClaseRequest) => apiRequest(`/clases/${encodeURIComponent(id)}`, { method: 'PUT', body: JSON.stringify(clase) }),
  quitar: (id: string) => apiRequest(`/clases/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  reservas: (id: string, fecha: string) => apiRequest(`/clases/${encodeURIComponent(id)}/reservas?fecha=${encodeURIComponent(fecha)}`),
  reservar: (id: string, reserva: { fecha: string; socioId: string }, clave?: string) => apiRequest(`/clases/${encodeURIComponent(id)}/reservas`, {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify(reserva),
  }),
  soltar: (reservaId: string) => apiRequest(`/clases/reservas/${encodeURIComponent(reservaId)}`, { method: 'DELETE' }),
  asistencia: (reservaId: string, asistio: boolean) => apiRequest(`/clases/reservas/${encodeURIComponent(reservaId)}/asistencia`, {
    method: 'PUT',
    body: JSON.stringify({ asistio }),
  }),
};

/** La caja de una sucursal. Sin decir cuál, la de quien pregunta. */
export const cajaApi = {
  abierta: (sucursalId?: string) => apiRequest(`/caja${deSucursal(sucursalId)}`),
  cierres: (sucursalId?: string) => apiRequest(`/caja/cierres${deSucursal(sucursalId)}`),
  cierre: (id: string) => apiRequest(`/caja/cierres/${encodeURIComponent(id)}`),
  cerrar: (datos: { sucursalId: string; fondo: number; contado: number; nota: string | null }, clave?: string) => apiRequest('/caja/cierres', {
    method: 'POST',
    headers: conClave(clave),
    body: JSON.stringify(datos),
  }),
};

export const operacionApi = {
  perfil: () => apiRequest('/operacion/me'),
  actualizarFoto: (fotoUrl: string) => apiRequest('/operacion/me/foto', {
    method: 'PUT',
    body: JSON.stringify({ fotoUrl }),
  }),
  inicioRecepcion: () => apiRequest('/operacion/recepcion/inicio'),
  asistenciasRecientes: () => apiRequest('/operacion/asistencias/recientes'),
  pagos: () => apiRequest('/operacion/pagos'),
  membresias: () => apiRequest('/operacion/membresias'),
  notificaciones: () => apiRequest('/operacion/notificaciones'),
  marcarNotificacionLeida: (id: string) => apiRequest(`/operacion/notificaciones/${id}/leer`, { method: 'PATCH' }),
  pagosSocio: (socioId: string) => apiRequest(`/operacion/pagos/socio/${socioId}`),
  rutinasSocio: (socioId: string) => apiRequest(`/operacion/socio/${socioId}/rutinas`),
  entrenadorDashboard: () => apiRequest('/operacion/entrenador/dashboard'),
  entrenadorClientes: () => apiRequest('/operacion/entrenador/clientes'),
  entrenadorPerfil: () => apiRequest('/operacion/entrenador/perfil'),
};

export const configuracionApi = {
  /** La marca pública del gimnasio elegido en este navegador (sirve sin sesión). */
  obtener: () => apiRequest('/configuracion'),
  /** La marca pública de un gimnasio por su slug, sin cambiar el que recuerda el navegador. */
  obtenerDe: (slug: string) => apiRequest('/configuracion', { skipAuth: true, headers: { 'X-Gimnasio-Slug': slug } }),
  /** La del gimnasio de la sesión: es la que se edita, aunque el navegador recuerde el slug de otro. */
  obtenerDelGimnasio: () => apiRequest('/configuracion', { headers: { 'X-Gimnasio-Slug': '' } }),
  guardar: (configuracion: Record<string, unknown>) => apiRequest('/configuracion', {
    method: 'PUT',
    body: JSON.stringify(configuracion),
  }),
};

export const notificacionesApi = {
  listarGlobales: () => apiRequest('/notificaciones/globales'),
  crearGlobal: ({ tipo, titulo, mensaje }: { tipo: string; titulo: string; mensaje: string }) => apiRequest('/notificaciones/globales', {
    method: 'POST',
    body: JSON.stringify({ tipo, titulo, mensaje }),
  }),
};

/** Cierra la sesión también en el servidor (borra la cookie HttpOnly). Nunca falla. */
export const cerrarSesionServidor = (): Promise<void> =>
  authApi.logout().then(() => undefined).catch(() => undefined);

export interface CuentaBancaria {
  id: string;
  banco: string;
  tipoCuenta: 'Ahorro' | 'Corriente';
  numeroCuenta: string;
  titular: string;
  moneda: 'NIO' | 'USD';
  activa: boolean;
  /** Página del banco o la pasarela donde el socio paga con tarjeta. */
  enlacePago?: string | null;
}

export type CuentaBancariaRequest = Omit<CuentaBancaria, 'id'>;

export const cuentasBancariasApi = {
  listar: (todas = false) => apiRequest<CuentaBancaria[]>(`/cuentas-bancarias${todas ? '?todas=true' : ''}`),
  crear: (cuenta: CuentaBancariaRequest) => apiRequest<CuentaBancaria>('/cuentas-bancarias', {
    method: 'POST',
    body: JSON.stringify(cuenta),
  }),
  actualizar: (id: string, cuenta: CuentaBancariaRequest) => apiRequest<CuentaBancaria>(`/cuentas-bancarias/${id}`, {
    method: 'PUT',
    body: JSON.stringify(cuenta),
  }),
  desactivar: (id: string) => apiRequest(`/cuentas-bancarias/${id}`, { method: 'DELETE' }),
};

export interface SolicitudPago {
  id: string;
  socioId: string;
  socio: string;
  sucursal?: string | null;
  tipoMembresia: string;
  monto: number;
  banco: string;
  tipoCuenta: string;
  numeroCuenta: string;
  moneda: string;
  referencia: string;
  comprobanteUrl?: string | null;
  estado: 'Pendiente' | 'Aprobada' | 'Rechazada';
  motivoRechazo?: string | null;
  fechaCreacion: string;
  fechaRevision?: string | null;
  revisadoPor?: string | null;
  numeroFactura?: string | null;
}

export const transferenciasApi = {
  listar: (estado = 'Pendiente') => apiRequest<SolicitudPago[]>(`/pagos/solicitudes${estado ? `?estado=${encodeURIComponent(estado)}` : ''}`),
  aprobar: (id: string, clave?: string) => apiRequest(`/pagos/solicitudes/${id}/aprobar`, { method: 'POST', headers: conClave(clave) }),
  rechazar: (id: string, motivo: string) => apiRequest(`/pagos/solicitudes/${id}/rechazar`, {
    method: 'POST',
    body: JSON.stringify({ motivo }),
  }),
};

export const ajusteStockApi = {
  ajustar: (productoId: string, cantidad: number, motivo: string) => apiRequest(`/inventario/${productoId}/ajuste-stock`, {
    method: 'POST',
    body: JSON.stringify({ cantidad, motivo }),
  }),
  historial: (productoId: string) => apiRequest(`/inventario/${productoId}/ajustes`),
};
