import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ApiError, apiRequest, authApi, authStorage, configuracionApi, finanzasApi, pagosApi, personalApi, plataformaApi, rutinasApi,
  transferenciasApi, ventasApi,
} from './api';
import { CLAVE_CUENTA_ACTUAL, CLAVE_ULTIMO_CIERRE, mensajeDelUltimoCierre } from '../utils/cuentaActual';

const fetchMock = vi.fn();

const respuesta = (cuerpo: string | null, status = 200, contentType?: string): Response =>
  new Response(cuerpo, { status, headers: contentType ? { 'Content-Type': contentType } : {} });

const problema = (detail: string, status: number, codigo: string): Response =>
  respuesta(JSON.stringify({ type: 'about:blank', status, detail, codigo }), status, 'application/problem+json;charset=UTF-8');

const cabecerasEnviadas = (): Record<string, string> =>
  (fetchMock.mock.calls[0][1] as { headers: Record<string, string> }).headers;

beforeEach(() => {
  fetchMock.mockReset();
  localStorage.removeItem('saasgym_gym_slug');
  vi.stubGlobal('fetch', fetchMock);
  // window.location.href = '/login' no se puede ejecutar de verdad en jsdom: se reemplaza.
  vi.stubGlobal('location', { href: 'http://localhost/admin' });
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('la sucursal elegida es de un gimnasio', () => {
  it('se conserva al volver a entrar al mismo y se olvida al entrar a otro', () => {
    authStorage.setGymSlug('iron-norte');
    localStorage.setItem('global_sucursal_id', 's1');
    authStorage.setGymSlug('Iron-Norte');
    expect(localStorage.getItem('global_sucursal_id')).toBe('s1');
    authStorage.setGymSlug('gimnasio-demo');
    expect(localStorage.getItem('global_sucursal_id')).toBeNull();
    expect(authStorage.getGymSlug()).toBe('gimnasio-demo');
  });
});

describe('apiRequest: cabecera Accept', () => {
  it('pide application/json ANTES que problem+json', async () => {
    fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json'));

    await apiRequest('/socios');

    // Regresión de producción: con problem+json primero, Spring negociaba también las respuestas
    // EXITOSAS como application/problem+json y la web dejaba de parsear el JSON.
    const accept = cabecerasEnviadas().Accept;
    expect(accept.indexOf('application/json')).toBeGreaterThanOrEqual(0);
    expect(accept.indexOf('application/json')).toBeLessThan(accept.indexOf('application/problem+json'));
    expect(accept).toMatch(/application\/problem\+json;\s*q=0\.\d/);
  });

  it('manda el mismo valor exacto que fija el test del backend (AcceptDeLosClientesTest)', async () => {
    fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json'));

    await apiRequest('/socios');

    expect(cabecerasEnviadas().Accept).toBe('application/json, application/problem+json;q=0.9, */*;q=0.8');
  });
});

describe('apiRequest: autenticación y sucursal', () => {
  it('envía el token y la sucursal elegida', async () => {
    localStorage.setItem('saasgym_token', 'tok-123');
    localStorage.setItem('global_sucursal_id', 'suc-9');
    localStorage.setItem('saasgym_gym_slug', 'titan-gym');
    fetchMock.mockResolvedValue(respuesta('[]', 200, 'application/json'));

    await apiRequest('/socios');

    expect(cabecerasEnviadas().Authorization).toBe('Bearer tok-123');
    expect(cabecerasEnviadas()['X-Gimnasio-Slug']).toBe('titan-gym');
    expect(cabecerasEnviadas()['X-Sucursal-Id']).toBe('suc-9');
  });

  it('la configuración que se va a editar es la del gimnasio de la sesión, no la del slug guardado', async () => {
    localStorage.setItem('saasgym_gym_slug', 'otro-gym');
    fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json'));

    await configuracionApi.obtenerDelGimnasio();

    expect(cabecerasEnviadas()['X-Gimnasio-Slug']).toBe('');
  });

  it('con skipAuth no envía el token y con ignoreSucursal no envía la sucursal', async () => {
    localStorage.setItem('saasgym_token', 'tok-123');
    localStorage.setItem('global_sucursal_id', 'suc-9');
    fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json'));

    await apiRequest('/x', { skipAuth: true, ignoreSucursal: true });

    expect(cabecerasEnviadas()).not.toHaveProperty('Authorization');
    expect(cabecerasEnviadas()).not.toHaveProperty('X-Sucursal-Id');
  });

  it('normaliza la ruta (con o sin barra inicial)', async () => {
    // Una respuesta nueva por llamada: el cuerpo de un Response solo se puede leer una vez.
    fetchMock.mockImplementation(() => Promise.resolve(respuesta('{}', 200, 'application/json')));

    await apiRequest('socios');
    await apiRequest('/socios');

    expect(fetchMock.mock.calls[0][0]).toBe(fetchMock.mock.calls[1][0]);
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/socios$/);
  });
});

describe('apiRequest: respuestas exitosas', () => {
  it('parsea application/json', async () => {
    fetchMock.mockResolvedValue(respuesta('{"id":7,"nombre":"Ana"}', 200, 'application/json'));

    await expect(apiRequest('/socios/7')).resolves.toEqual({ id: 7, nombre: 'Ana' });
  });

  it('parsea también application/*+json', async () => {
    fetchMock.mockResolvedValue(respuesta('{"ok":true}', 200, 'application/vnd.api+json'));

    await expect(apiRequest('/x')).resolves.toEqual({ ok: true });
  });

  it('devuelve texto cuando la respuesta no es JSON', async () => {
    fetchMock.mockResolvedValue(respuesta('Hemos enviado un correo', 200, 'text/plain;charset=UTF-8'));

    await expect(apiRequest('/auth/forgot-password')).resolves.toBe('Hemos enviado un correo');
  });

  it('devuelve null en un 204', async () => {
    fetchMock.mockResolvedValue(respuesta(null, 204));

    await expect(apiRequest('/personal/1', { method: 'DELETE' })).resolves.toBeNull();
  });
});

describe('apiRequest: errores RFC 9457', () => {
  it('lanza ApiError con el detail, el status y el código de problem+json', async () => {
    fetchMock.mockResolvedValue(problema('El enlace de restablecimiento no es valido o ya fue usado', 400, 'REGLA_NEGOCIO'));

    const error = await apiRequest('/auth/reset-password').catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({
      message: 'El enlace de restablecimiento no es valido o ya fue usado',
      status: 400,
      codigo: 'REGLA_NEGOCIO',
    });
  });

  it('con un cuerpo de texto plano (API vieja) usa el texto como mensaje y no inventa código', async () => {
    fetchMock.mockResolvedValue(respuesta('Stock insuficiente para Proteína', 400, 'text/plain;charset=UTF-8'));

    const error = await apiRequest('/ventas/productos').catch((e: unknown) => e);

    expect(error).toMatchObject({ message: 'Stock insuficiente para Proteína', status: 400, codigo: null });
  });

  it('con cuerpo vacío usa un mensaje genérico con el status', async () => {
    fetchMock.mockResolvedValue(respuesta('', 500));

    const error = await apiRequest('/x').catch((e: unknown) => e);

    expect(error).toMatchObject({ message: 'Error 500 al conectar con la API', status: 500 });
  });

  it('si problem+json viene corrupto no explota: usa el mensaje genérico', async () => {
    fetchMock.mockResolvedValue(respuesta('{no-es-json', 503, 'application/problem+json'));

    const error = await apiRequest('/x').catch((e: unknown) => e);

    expect(error).toMatchObject({ message: 'Error 503 al conectar con la API', status: 503, codigo: null });
  });

  it('un 503 de dependencia caída conserva su código', async () => {
    fetchMock.mockResolvedValue(problema('El servicio no esta disponible temporalmente.', 503, 'SERVICIO_NO_DISPONIBLE'));

    await expect(apiRequest('/asistencias/qr-validacion')).rejects.toMatchObject({
      status: 503,
      codigo: 'SERVICIO_NO_DISPONIBLE',
    });
  });
});

describe('apiRequest: 401 y sesión vencida', () => {
  beforeEach(() => {
    localStorage.setItem('saasgym_token', 'vencido');
    localStorage.setItem('saasgym_user', JSON.stringify({ email: 'x@x.com', rol: 'ROLE_ADMIN' }));
    localStorage.setItem(CLAVE_CUENTA_ACTUAL, JSON.stringify({ username: 'x@x.com', role: 'Administrador' }));
  });

  it('cierra la sesión COMPLETA y manda a /login', async () => {
    fetchMock.mockResolvedValue(problema('Tu sesión expiró', 401, 'NO_AUTENTICADO'));

    await expect(apiRequest('/socios')).rejects.toMatchObject({ status: 401, codigo: 'NO_AUTENTICADO' });

    // La sesión vive en dos lugares; si solo se limpiara uno, /login volvía a /admin en loop.
    expect(localStorage.getItem('saasgym_token')).toBeNull();
    expect(localStorage.getItem('saasgym_user')).toBeNull();
    expect(localStorage.getItem(CLAVE_CUENTA_ACTUAL)).toBeNull();
    expect(JSON.parse(localStorage.getItem(CLAVE_ULTIMO_CIERRE) ?? '{}')).toMatchObject({ motivo: 'sesion-expirada' });
    expect(window.location.href).toBe('/login');
  });

  it.each(['SUSCRIPCION_VENCIDA', 'GIMNASIO_NO_DISPONIBLE'])('con %s el inicio de sesión recibe el motivo que manda la API', async (codigo) => {
    fetchMock.mockResolvedValue(problema('Motivo de la API.', 401, codigo));

    await expect(apiRequest('/socios')).rejects.toMatchObject({ status: 401, codigo, message: 'Motivo de la API.' });

    expect(localStorage.getItem('saasgym_user')).toBeNull();
    expect(mensajeDelUltimoCierre()).toBe('Motivo de la API.');
    expect(window.location.href).toBe('/login');
  });

  it('una sesión que solo venció no deja ningún mensaje', async () => {
    fetchMock.mockResolvedValue(problema('Tu sesión expiró', 401, 'NO_AUTENTICADO'));

    await expect(apiRequest('/socios')).rejects.toMatchObject({ status: 401 });

    expect(mensajeDelUltimoCierre()).toBe('');
  });

  it('con sesión de plataforma manda a la puerta de la plataforma', async () => {
    localStorage.setItem('saasgym_user', JSON.stringify({ email: 'p@ejemplo.com', rol: 'ROLE_SUPERADMIN' }));
    fetchMock.mockResolvedValue(problema('Tu sesión expiró', 401, 'NO_AUTENTICADO'));

    await expect(plataformaApi.listar()).rejects.toMatchObject({ status: 401 });

    expect(localStorage.getItem('saasgym_user')).toBeNull();
    expect(window.location.href).toBe('/plataforma/acceso');
  });

  it('con skipAuth un 401 NO cierra la sesión ni redirige (p. ej. login con clave mala)', async () => {
    fetchMock.mockResolvedValue(problema('Correo o contraseña incorrectos.', 401, 'CREDENCIALES_INVALIDAS'));

    await expect(apiRequest('/auth/login', { skipAuth: true })).rejects.toMatchObject({
      message: 'Correo o contraseña incorrectos.',
      status: 401,
    });

    expect(localStorage.getItem('saasgym_token')).toBe('vencido');
    expect(window.location.href).toBe('http://localhost/admin');
  });
});

describe('apiRequest: fallos de conexión', () => {
  it('un fallo de red NO es un ApiError (no tiene status): la pantalla lo distingue de un rechazo de la API', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    const error = await apiRequest('/auth/login').catch((e: unknown) => e);

    expect(error).toBeInstanceOf(TypeError);
    expect(error).not.toBeInstanceOf(ApiError);
    expect((error as { status?: number }).status).toBeUndefined();
  });
});

describe('plataforma', () => {
  const llamada = () => {
    const [url, opciones] = fetchMock.mock.calls[0] as [string, { method?: string; body?: string }];
    return [opciones.method ?? 'GET', url, opciones.body ? JSON.parse(opciones.body) : undefined];
  };

  beforeEach(() => fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json')));

  it('el login no lleva gimnasio ni cambia el que recuerda el navegador', async () => {
    localStorage.setItem('saasgym_gym_slug', 'iron-norte');
    await authApi.loginPlataforma('p@ejemplo.com', 'clave');
    expect(llamada()).toEqual(['POST', '/api/auth/plataforma/login', { email: 'p@ejemplo.com', password: 'clave' }]);
    expect(authStorage.getGymSlug()).toBe('iron-norte');
  });

  it('cada operación usa su ruta, sin la sucursal de ningún gimnasio', async () => {
    localStorage.setItem('global_sucursal_id', 'suc-9');
    const casos: [() => Promise<unknown>, unknown[]][] = [
      [() => plataformaApi.listar(), ['GET', '/api/plataforma/gimnasios', undefined]],
      [() => plataformaApi.cambiarEstado('g1', false), ['PATCH', '/api/plataforma/gimnasios/g1/estado', { activo: false }]],
      [() => plataformaApi.cambiarMoneda('g1', 'USD'), ['PUT', '/api/plataforma/gimnasios/g1/moneda', { moneda: 'USD' }]],
      [() => plataformaApi.administradores('g1'), ['GET', '/api/plataforma/gimnasios/g1/administradores', undefined]],
      [() => plataformaApi.enlaceAcceso('g1', 'u1'), ['POST', '/api/plataforma/gimnasios/g1/administradores/u1/enlace-acceso', undefined]],
    ];
    for (const [pedir, esperado] of casos) {
      fetchMock.mockClear();
      fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json'));
      await pedir();
      expect(llamada()).toEqual(esperado);
      expect(cabecerasEnviadas()).not.toHaveProperty('X-Sucursal-Id');
    }
  });
});

describe('personalApi.registrar', () => {
  it('envía la fotoUrl preparada en el cuerpo del registro', async () => {
    fetchMock.mockResolvedValue(respuesta('{"id":"personal-1"}', 200, 'application/json'));
    const fotoUrl = 'data:image/webp;base64,AA==';

    await personalApi.registrar({
      nombres: 'Ana',
      apellidos: 'Prueba',
      email: 'ana@ejemplo.com',
      password: 'Temporal123!',
      rol: 'ROLE_ENTRENADOR',
      fotoUrl,
    });

    expect(JSON.parse(fetchMock.mock.calls[0][1].body as string)).toMatchObject({ fotoUrl });
  });
});

describe('authApi y authStorage', () => {
  it('login manda email, password y slug por POST /auth/login', async () => {
    fetchMock.mockResolvedValue(
      respuesta(JSON.stringify({ id: '1', token: 't', email: 'a@a.com', rol: 'ROLE_ADMIN' }), 200, 'application/json'),
    );

    const sesion = await authApi.login('a@a.com', 'clave', ' Titan-Gym ');

    expect(sesion.rol).toBe('ROLE_ADMIN');
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/auth\/login$/);
    expect(fetchMock.mock.calls[0][1]).toMatchObject({
      method: 'POST',
      body: '{"email":"a@a.com","password":"clave","gimnasioSlug":" Titan-Gym "}',
    });
    expect(cabecerasEnviadas()['X-Gimnasio-Slug']).toBe('titan-gym');
  });

  it('setSession guarda el token aparte del usuario y clear borra ambos', () => {
    authStorage.setSession({ id: '1', token: 'secreto', email: 'a@a.com', rol: 'ROLE_ADMIN' });

    expect(authStorage.getToken()).toBe('secreto');
    expect(authStorage.getUser()).toEqual({ id: '1', email: 'a@a.com', rol: 'ROLE_ADMIN' });
    // El token nunca se guarda dentro del objeto de usuario.
    expect(localStorage.getItem('saasgym_user')).not.toContain('secreto');

    authStorage.clear();

    expect(authStorage.getToken()).toBeNull();
    expect(authStorage.getUser()).toBeNull();
  });

  it('getUser tolera un valor corrupto', () => {
    localStorage.setItem('saasgym_user', '{corrupto');

    expect(authStorage.getUser()).toBeNull();
  });
});

describe('authApi.restablecerPassword: gimnasio del enlace', () => {
  it('usa el gimnasio que trae el enlace del correo, no el guardado en el navegador', async () => {
    localStorage.setItem('saasgym_gym_slug', 'spartan-gym');
    fetchMock.mockResolvedValue(respuesta('{"mensaje":"ok"}', 200, 'application/json'));

    await authApi.restablecerPassword({ token: 'abc', password: 'Clave-Segura-9', gimnasioSlug: 'Gym-Norte' });

    expect(cabecerasEnviadas()['X-Gimnasio-Slug']).toBe('gym-norte');
    // Queda guardado para que el login siguiente ya venga con ese gimnasio.
    expect(authStorage.getGymSlug()).toBe('gym-norte');
  });

  it('sin gimnasio en el enlace (enlaces viejos) usa el guardado', async () => {
    localStorage.setItem('saasgym_gym_slug', 'titan-gym');
    fetchMock.mockResolvedValue(respuesta('{"mensaje":"ok"}', 200, 'application/json'));

    await authApi.restablecerPassword({ token: 'abc', password: 'Clave-Segura-9' });

    expect(cabecerasEnviadas()['X-Gimnasio-Slug']).toBe('titan-gym');
  });
});

describe('envíos que no se deben repetir', () => {
  it.each([
    ['asignar rutina', () => rutinasApi.crear({ nombre: 'Fuerza' }, 'clave-123456')],
    ['rutina global', () => rutinasApi.crearGlobal({ nombre: 'Fuerza' }, 'clave-123456')],
    ['cobrar membresía', () => pagosApi.renovar({ idSocio: 's', idTipoMembresia: 1, metodoPago: 'Efectivo' }, 'clave-123456')],
    ['aprobar transferencia', () => transferenciasApi.aprobar('t1', 'clave-123456')],
    ['vender', () => ventasApi.venderProducto({}, 'clave-123456')],
    ['cobrar pedido', () => ventasApi.confirmarPedido('ABC', {}, 'clave-123456')],
    ['anotar movimiento', () => finanzasApi.crear({ concepto: 'Luz' } as never, 'clave-123456')],
  ])('%s manda la Idempotency-Key', async (_nombre, llamar) => {
    fetchMock.mockResolvedValue(respuesta('{}', 200, 'application/json'));

    await llamar();

    expect(cabecerasEnviadas()['Idempotency-Key']).toBe('clave-123456');
  });
});

describe('cuando no hay respuesta', () => {
  const fallar = (peticion: Promise<unknown>) => peticion.then(() => { throw new Error('debía fallar'); }, (error: Error) => error);

  it('con clave promete que se puede reintentar sin duplicar', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    const error = await fallar(rutinasApi.crear({}, 'clave-123456'));

    expect(error.message).toBe('No hubo respuesta del servidor. Lo que escribiste sigue aquí: puedes reintentar sin que se duplique.');
    // Sigue siendo un TypeError sin status: las pantallas lo reconocen como fallo de conexión.
    expect(error).toBeInstanceOf(TypeError);
    expect((error as { status?: number }).status).toBeUndefined();
  });

  it('sin clave no lo promete', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    const error = await fallar(apiRequest('/inventario', { method: 'POST', body: '{}' }));

    expect(error.message).toBe('No hubo respuesta del servidor. Lo que escribiste sigue aquí; antes de reintentar, revisa si ya se guardó.');
  });

  it('al leer o al iniciar sesión solo pide revisar la conexión', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    const esperado = 'No hubo respuesta del servidor. Revisa tu conexión e inténtalo de nuevo.';

    expect((await fallar(apiRequest('/socios'))).message).toBe(esperado);
    expect((await fallar(apiRequest('/auth/login', { method: 'POST', body: '{}', skipAuth: true }))).message).toBe(esperado);
  });

  it('un 504 del reenvío es lo mismo, y conserva su status', async () => {
    fetchMock.mockResolvedValue(respuesta('<html>ROUTER_EXTERNAL_TARGET_ERROR</html>', 504, 'text/html'));

    const error = await fallar(rutinasApi.crear({}, 'clave-123456'));

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(504);
    expect(error.message).toContain('puedes reintentar sin que se duplique');
  });

  it('una cancelación no se disfraza de fallo de red', async () => {
    fetchMock.mockRejectedValue(new DOMException('cancelado', 'AbortError'));

    expect((await fallar(apiRequest('/socios'))).name).toBe('AbortError');
  });
});

describe('respuestas de un envío', () => {
  it('marca la que la API repite porque ya estaba guardada', async () => {
    fetchMock.mockResolvedValueOnce(new Response('{"total":1}', { status: 200, headers: { 'Content-Type': 'application/json' } }))
      .mockResolvedValueOnce(new Response('{"total":1}', { status: 200, headers: { 'Content-Type': 'application/json', 'Idempotency-Replayed': 'true' } }));

    expect(await apiRequest('/pagos/renovar', { method: 'POST', body: '{}' })).toEqual({ total: 1 });
    expect(await apiRequest('/pagos/renovar', { method: 'POST', body: '{}' })).toEqual({ total: 1, repetido: true });
  });

  it('si la conexión se corta mientras llega, tampoco sale en inglés', async () => {
    const cortada = new ReadableStream({ start(control) { control.error(new TypeError('network error')); } });
    fetchMock.mockResolvedValue(new Response(cortada, { status: 200, headers: { 'Content-Type': 'application/json' } }));

    await expect(rutinasApi.crear({}, 'clave-123456')).rejects.toThrow('No hubo respuesta del servidor.');
  });
});
