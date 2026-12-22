import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import Login from './Login';
import { CLAVE_CUENTA_ACTUAL, cerrarSesionActual } from '../utils/cuentaActual';
import { INTERVALO_REINTENTO_MS, reiniciarEstadoDespertar } from '../utils/despertarApi';

// La marca pide la configuración del gimnasio por red; en estas pruebas
// no interesa, y así el único fetch es el del login.
vi.mock('../utils/marcaAcceso', () => {
  const marca = { nombre: 'Iron Norte', logo: '', esProducto: false, estado: 'lista', estilo: {} };
  return { useMarcaAcceso: () => marca, MARCA_PRODUCTO: { ...marca, nombre: 'SaasGym', esProducto: true } };
});

const fetchMock = vi.fn();

const json = (cuerpo: unknown, status = 200, tipo = 'application/json'): Response =>
  new Response(JSON.stringify(cuerpo), { status, headers: { 'Content-Type': tipo } });

const problema = (detail: string, status: number, codigo: string): Response =>
  json({ type: 'about:blank', status, detail, codigo }, status, 'application/problem+json');

const renderizar = () =>
  render(
    <MemoryRouter initialEntries={['/login']}>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/admin" element={<p>Panel de administración</p>} />
        <Route path="/recepcion" element={<p>Panel de recepción</p>} />
      </Routes>
    </MemoryRouter>,
  );

async function completarYEnviar(rol = '') {
  const usuario = userEvent.setup();
  await usuario.type(screen.getByLabelText('Correo electrónico'), 'admin@saasgym.com');
  await usuario.type(screen.getByLabelText('Contraseña'), 'clave-de-prueba');
  if (rol) await usuario.selectOptions(screen.getByLabelText(/^Rol/), rol);
  await usuario.click(screen.getByRole('button', { name: 'Iniciar sesión' }));
}

beforeEach(() => {
  localStorage.setItem('saasgym_gym_slug', 'iron-norte');
  fetchMock.mockReset();
  vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('Login: mensajes de error', () => {
  it('si a la persona la sacó la API, al llegar dice por qué', () => {
    cerrarSesionActual('sesion-expirada', 'El gimnasio no está disponible.');

    renderizar();

    expect(screen.getByRole('alert')).toHaveTextContent('El gimnasio no está disponible.');
  });

  it('credenciales inválidas: muestra el detalle REAL que manda la API', async () => {
    fetchMock.mockResolvedValue(problema('Correo o contraseña incorrectos.', 400, 'CREDENCIALES_INVALIDAS'));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByText('Correo o contraseña incorrectos.')).toBeInTheDocument();
    expect(screen.queryByText(/No se pudo conectar/)).not.toBeInTheDocument();
  });

  it('fallo de conexión o CORS: NO culpa a las credenciales', async () => {
    // Regresión real: un origen bloqueado por CORS mostraba "verifica tus credenciales".
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByText('No se pudo conectar con la API. Verifica tu conexión a internet.')).toBeInTheDocument();
    // El subtítulo "Ingresa tus credenciales..." es parte del diseño; lo que no debe aparecer es
    // el mensaje viejo que culpaba a las credenciales de un fallo de red.
    expect(screen.queryByText(/verifica tus credenciales/i)).not.toBeInTheDocument();
  });

  it('un 503 con problem+json muestra el mensaje de indisponibilidad de la API', async () => {
    fetchMock.mockResolvedValue(problema('El servicio no esta disponible temporalmente.', 503, 'SERVICIO_NO_DISPONIBLE'));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByText('El servicio no esta disponible temporalmente.')).toBeInTheDocument();
  });

  it('el rol elegido no coincide con el de la cuenta: avisa y no deja la sesión guardada', async () => {
    fetchMock.mockResolvedValue(json({ id: '1', token: 't', email: 'admin@saasgym.com', rol: 'ROLE_ADMIN' }));

    renderizar();
    await completarYEnviar('ROLE_RECEPCIONISTA');

    expect(await screen.findByText('El rol seleccionado no coincide con el usuario autenticado.')).toBeInTheDocument();
    expect(localStorage.getItem('saasgym_token')).toBeNull();
  });

  it('el selector no ofrece Superadmin', () => {
    renderizar();

    expect(screen.queryByRole('option', { name: 'Superadmin' })).not.toBeInTheDocument();
  });

  it('la cuenta de plataforma no entra por aquí', async () => {
    fetchMock.mockResolvedValue(json({ id: '9', token: 'tok', email: 'super@saasgym.com', rol: 'ROLE_SUPERADMIN' }));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByText('Tu rol no tiene acceso al panel web administrativo.')).toBeInTheDocument();
    expect(localStorage.getItem('saasgym_token')).toBeNull();
  });

  it('un rol sin acceso al panel web (socio) se rechaza', async () => {
    fetchMock.mockResolvedValue(json({ id: '1', token: 't', email: 'socio@saasgym.com', rol: 'ROLE_SOCIO' }));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByText('Tu rol no tiene acceso al panel web administrativo.')).toBeInTheDocument();
    expect(localStorage.getItem('saasgym_token')).toBeNull();
  });
});

describe('Login: inicio de sesión correcto', () => {
  it('un administrador entra a /admin y queda la sesión guardada en los dos lugares', async () => {
    fetchMock.mockResolvedValue(json({ id: '1', token: 'tok', email: 'admin@saasgym.com', rol: 'ROLE_ADMIN' }));

    renderizar();
    await completarYEnviar('ROLE_ADMIN');

    expect(await screen.findByText('Panel de administración')).toBeInTheDocument();
    expect(localStorage.getItem('saasgym_token')).toBe('tok');
    expect(JSON.parse(localStorage.getItem(CLAVE_CUENTA_ACTUAL) ?? '{}')).toMatchObject({
      username: 'admin@saasgym.com',
      role: 'Administrador',
    });
  });

  it('al entrar trae la marca y la moneda del gimnasio que se escribió', async () => {
    localStorage.setItem('saasGym.settings', JSON.stringify({ gymName: 'Otro', currency: 'NIO' }));
    fetchMock.mockImplementation(async (url: string) => (String(url).includes('/configuracion')
      ? json({ gymName: 'Iron Norte', currency: 'USD' })
      : json({ id: '1', token: 'tok', email: 'admin@saasgym.com', rol: 'ROLE_ADMIN' })));

    renderizar();
    await completarYEnviar('ROLE_ADMIN');

    await screen.findByText('Panel de administración');
    await waitFor(() => expect(JSON.parse(localStorage.getItem('saasGym.settings') ?? '{}')).toMatchObject({
      gymName: 'Iron Norte', currency: 'USD',
    }));
  });

  it('un recepcionista entra a /recepcion', async () => {
    fetchMock.mockResolvedValue(json({ id: '2', token: 'tok', email: 'recepcion@saasgym.com', rol: 'ROLE_RECEPCIONISTA' }));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByText('Panel de recepción')).toBeInTheDocument();
  });

  it('mientras espera a la API el botón avisa y se desactiva', async () => {
    let resolver: (r: Response) => void = () => undefined;
    fetchMock.mockReturnValue(new Promise<Response>((r) => { resolver = r; }));

    renderizar();
    await completarYEnviar();

    expect(await screen.findByRole('button', { name: 'Iniciando sesión…' })).toBeDisabled();

    resolver(problema('Correo o contraseña incorrectos.', 400, 'CREDENCIALES_INVALIDAS'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Iniciar sesión' })).toBeEnabled());
  });
});

describe('Login: API en arranque en frío', () => {
  it('si el ingreso tarda, explica que el servidor se está activando', async () => {
    let responder: (respuesta: Response) => void = () => {};
    fetchMock.mockReturnValue(new Promise<Response>((resolver) => { responder = resolver; }));

    renderizar();
    await completarYEnviar();
    expect(screen.queryByText(/servidor se está activando/)).not.toBeInTheDocument();

    const aviso = await screen.findByText(/servidor se está activando/, {}, { timeout: 8000 });
    expect(aviso).toBeInTheDocument();
    expect(aviso).toHaveTextContent('puede tardar hasta 4 minutos');

    responder(problema('Correo o contraseña incorrectos.', 400, 'CREDENCIALES_INVALIDAS'));
    await waitFor(() => expect(screen.queryByText(/servidor se está activando/)).not.toBeInTheDocument());
  }, 15000);
});

describe('Login: correo sin confirmar', () => {
  it('pide el código de 6 dígitos y al confirmarlo entra', async () => {
    fetchMock
      .mockResolvedValueOnce(problema('Confirma tu correo: escribe el código de 6 dígitos que te enviamos.', 403, 'CORREO_NO_VERIFICADO'))
      .mockResolvedValueOnce(json({ id: '1', email: 'admin@saasgym.com', rol: 'ROLE_ADMIN' }));

    renderizar();
    await completarYEnviar();

    const campo = await screen.findByLabelText('Código de verificación');
    const usuario = userEvent.setup();
    await usuario.type(campo, '12a3456');
    expect(campo).toHaveProperty('value', '123456');
    await usuario.click(screen.getByRole('button', { name: 'Confirmar y activar cuenta' }));

    expect(await screen.findByText('Panel de administración')).toBeTruthy();
    const [url, opciones] = fetchMock.mock.calls[1];
    expect(String(url)).toContain('/auth/verificar-correo');
    expect(JSON.parse(String(opciones.body))).toEqual({ email: 'admin@saasgym.com', codigo: '123456' });
  });

  it('un código incorrecto muestra el mensaje de la API y deja intentar de nuevo', async () => {
    fetchMock
      .mockResolvedValueOnce(problema('Confirma tu correo.', 403, 'CORREO_NO_VERIFICADO'))
      .mockResolvedValueOnce(problema('El código no es correcto. Te quedan 4 intentos.', 400, 'REGLA_NEGOCIO'));

    renderizar();
    await completarYEnviar();
    const usuario = userEvent.setup();
    await usuario.type(await screen.findByLabelText('Código de verificación'), '000000');
    await usuario.click(screen.getByRole('button', { name: 'Confirmar y activar cuenta' }));

    expect((await screen.findByRole('alert')).textContent).toContain('Te quedan 4 intentos');
    expect(screen.getByLabelText('Código de verificación')).toHaveProperty('value', '');
  });
});

describe('Login: despertar la API', () => {
  const salud = (ok: boolean) => (ok ? json({ estado: 'ok' }) : new Response('', { status: 503 }));

  beforeEach(() => {
    reiniciarEstadoDespertar();
    vi.stubEnv('VITE_API_DIRECTA_URL', 'https://api.ejemplo.test');
    vi.useFakeTimers({ shouldAdvanceTime: true });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllEnvs();
    reiniciarEstadoDespertar();
  });

  it('mientras la API no responde: aviso y botón en espera; al responder se habilita', async () => {
    let sana = false;
    fetchMock.mockImplementation(async (url: string) => {
      if (String(url).startsWith('https://api.ejemplo.test/api/salud')) return salud(sana);
      throw new Error(`no esperado: ${url}`);
    });

    renderizar();

    expect(await screen.findByText('El servidor se está activando, puede tardar hasta 4 minutos')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Esperando al servidor/ })).toBeDisabled();

    sana = true;
    await vi.advanceTimersByTimeAsync(INTERVALO_REINTENTO_MS);

    expect(await screen.findByRole('button', { name: 'Iniciar sesión' })).toBeEnabled();
    expect(screen.queryByText('El servidor se está activando, puede tardar hasta 4 minutos')).not.toBeInTheDocument();
  });

  it('si el ingreso falla con un 502 del reenvío: muestra el aviso (no "verifica tu conexión") y reintenta', async () => {
    let intentosLogin = 0;
    fetchMock.mockImplementation(async (url: string) => {
      if (String(url).startsWith('https://api.ejemplo.test/api/salud')) return salud(true);
      if (String(url).includes('/configuracion')) return json({});
      intentosLogin += 1;
      if (intentosLogin === 1) return new Response('Bad gateway', { status: 502 });
      return json({ id: '1', email: 'admin@saasgym.com', rol: 'ROLE_ADMIN' });
    });

    renderizar();
    await screen.findByRole('button', { name: 'Iniciar sesión' });
    await completarYEnviar();

    expect(await screen.findByText('Panel de administración')).toBeInTheDocument();
    expect(intentosLogin).toBe(2);
    expect(screen.queryByText(/Verifica tu conexión/)).not.toBeInTheDocument();
  });
});

describe('Login: qué falta y en qué gimnasio', () => {
  it('dice junto a cada campo qué falta y no llama a la API', async () => {
    renderizar();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Iniciar sesión' }));

    expect(screen.getByLabelText('Correo electrónico')).toHaveAccessibleDescription('Escribe tu correo.');
    expect(screen.getByLabelText('Contraseña')).toHaveAccessibleDescription('Escribe tu contraseña.');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('sin gimnasio conocido pide su código', () => {
    localStorage.removeItem('saasgym_gym_slug');
    renderizar();
    expect(screen.getByLabelText('Código del gimnasio')).toHaveValue('');
  });

  it('con gimnasio conocido muestra su nombre y deja cambiarlo', async () => {
    renderizar();
    expect(screen.queryByLabelText('Código del gimnasio')).not.toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Cambiar gimnasio' }));
    expect(screen.getByLabelText('Código del gimnasio')).toHaveValue('iron-norte');
  });

  it('recuperar la contraseña manda el correo y el gimnasio de siempre', async () => {
    fetchMock.mockResolvedValue(json({}));
    renderizar();
    const usuario = userEvent.setup();
    await usuario.type(screen.getByLabelText('Correo electrónico'), 'admin@saasgym.com');
    await usuario.click(screen.getByRole('button', { name: '¿Olvidaste tu contraseña?' }));
    await usuario.click(screen.getByRole('button', { name: 'Enviar enlace' }));
    expect(await screen.findByText(/Si ese correo tiene una cuenta/)).toBeInTheDocument();
    expect(JSON.parse(String(fetchMock.mock.calls[0][1].body))).toMatchObject({ email: 'admin@saasgym.com' });
  });
});
