import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import temaInicial from '../public/tema-inicial.js?raw';

const fetchMock = vi.fn();

// Cada página se cambia por su nombre: aquí solo importa a cuál se llega.
vi.mock('./pages/Gimnasio/PortadaGimnasio.jsx', () => ({ default: () => <p>Portada del gimnasio</p> }));
vi.mock('./pages/Registro.jsx', () => ({ default: () => <p>Registro de socios</p> }));
vi.mock('./pages/Login.jsx', () => ({ default: () => <p>Login de gimnasios</p> }));
vi.mock('./pages/Admin/AdminLayout.jsx', () => ({ default: () => <p>Panel de administración</p> }));
vi.mock('./pages/Recepcionista/RecepcionistaLayout.jsx', () => ({ default: () => <p>Panel de recepción</p> }));
vi.mock('./pages/PantallaAsistencia/PantallaAsistencia.jsx', () => ({ default: () => <p>Pantalla de asistencia</p> }));
vi.mock('./pages/Plataforma/PlataformaLayout.jsx', () => ({ default: () => <p>Panel de plataforma</p> }));
vi.mock('./pages/Plataforma/AccesoPlataforma.jsx', () => ({ default: () => <p>Acceso de plataforma</p> }));

const abrir = (ruta, rol) => {
  if (rol) localStorage.setItem('saasgym_user', JSON.stringify({ id: '1', email: 'cuenta@ejemplo.com', rol }));
  window.history.replaceState(null, '', ruta);
  render(<App />);
};

const slugsPedidos = () => fetchMock.mock.calls
  .filter(([url]) => String(url).includes('/configuracion'))
  .map(([, opciones]) => opciones.headers['X-Gimnasio-Slug']);

const configuracionPedida = () => fetchMock.mock.calls.some(([url]) => String(url).includes('/configuracion'));

beforeEach(() => {
  localStorage.clear();
  window.scrollTo = vi.fn();
  fetchMock.mockReset();
  fetchMock.mockImplementation(async () => new Response(JSON.stringify({ gymName: 'Iron Norte' }), {
    status: 200, headers: { 'Content-Type': 'application/json' },
  }));
  vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('quién entra a cada panel', () => {
  it.each(['/admin', '/admin/rutinas', '/recepcion', '/pantalla-asistencia'])(
    'el superadmin que abre %s va a la plataforma',
    async (ruta) => {
      abrir(ruta, 'ROLE_SUPERADMIN');
      expect(await screen.findByText('Panel de plataforma')).toBeInTheDocument();
      expect(window.location.pathname).toBe('/plataforma');
    },
  );

  it('un administrador que abre la plataforma vuelve a su panel', async () => {
    abrir('/plataforma', 'ROLE_ADMIN');
    expect(await screen.findByText('Panel de administración')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/admin');
  });

  it('una recepcionista que abre la plataforma o /admin vuelve a su panel', async () => {
    abrir('/plataforma/registrar', 'ROLE_RECEPCIONISTA');
    expect(await screen.findByText('Panel de recepción')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/recepcion');
  });

  it('sin sesión, la plataforma pide entrar por su propia puerta', async () => {
    abrir('/plataforma');
    expect(await screen.findByText('Acceso de plataforma')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/plataforma/acceso');
  });

  it('sin sesión, /admin sigue pidiendo el login de siempre', async () => {
    abrir('/admin');
    expect(await screen.findByText('Login de gimnasios')).toBeInTheDocument();
  });

  it('un administrador entra a su panel y a la pantalla de asistencia', async () => {
    abrir('/pantalla-asistencia', 'ROLE_ADMIN');
    expect(await screen.findByText('Pantalla de asistencia')).toBeInTheDocument();
  });
});

describe('la plataforma no lleva la marca de ningún gimnasio', () => {
  it('no pide la configuración ni pone el nombre del gimnasio en la pestaña', async () => {
    localStorage.setItem('saasGym.settings', JSON.stringify({ gymName: 'Iron Norte' }));
    abrir('/plataforma/acceso');
    await screen.findByText('Acceso de plataforma');
    expect(configuracionPedida()).toBe(false);
    expect(document.title).toBe('Plataforma SaasGym');
  });

  // El script que corre antes de pintar la página, con un gimnasio guardado en el navegador.
  it.each([
    ['/plataforma', '/favicon.svg'],
    ['/plataforma/acceso', '/favicon.svg'],
    ['/', '/favicon.svg'],
    ['/login', 'data:image/svg+xml'],
  ])('al cargar %s el icono es %s', (ruta, esperado) => {
    const icono = Object.assign(document.createElement('link'), { rel: 'icon', href: '/favicon.svg' });
    document.head.append(icono);
    localStorage.setItem('saasGym.settings', JSON.stringify({ gymName: 'Iron Norte' }));
    window.history.replaceState(null, '', ruta);
    try {
      new Function(temaInicial)();
      expect(icono.getAttribute('href')).toContain(esperado);
    } finally {
      icono.remove();
    }
  });

  it('fuera de ella carga la marca del gimnasio que recuerda el navegador', async () => {
    localStorage.setItem('saasgym_gym_slug', 'iron-norte');
    abrir('/login');
    await waitFor(() => expect(document.title).toBe('Iron Norte'));
    expect(configuracionPedida()).toBe(true);
  });

  it('sin gimnasio conocido no carga la de ninguno: queda la del producto', async () => {
    abrir('/login');
    await screen.findByText('Login de gimnasios');
    await waitFor(() => expect(document.title).toBe('SaasGym'));
    expect(configuracionPedida()).toBe(false);
  });
});

describe('la portada es la del producto y cada gimnasio tiene la suya', () => {
  it.each(['/', '/privacidad', '/terminos', '/cookies'])('%s no usa la marca del último gimnasio', async (ruta) => {
    localStorage.setItem('saasGym.settings', JSON.stringify({ gymName: 'Iron Norte' }));
    abrir(ruta);
    expect(await screen.findByRole('heading', { level: 1 })).toBeInTheDocument();
    expect(document.title).toBe('SaasGym');
    expect(screen.queryByText(/Iron Norte/)).not.toBeInTheDocument();
    expect(configuracionPedida()).toBe(false);
  });

  it.each(['/privacidad', '/terminos', '/cookies'])('%s lleva al inicio mientras no esté publicada', async (ruta) => {
    abrir(ruta);
    expect(await screen.findByRole('heading', { level: 1, name: /Mira quién entra/ })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/');
  });

  it('un enlace a una sección no se queda arriba: solo sin sección se vuelve al inicio de la página', async () => {
    Element.prototype.scrollIntoView = vi.fn();
    abrir('/#funciones');
    await screen.findByRole('heading', { level: 1 });
    expect(window.scrollTo).not.toHaveBeenCalled();
    expect(Element.prototype.scrollIntoView).toHaveBeenCalled();
    delete Element.prototype.scrollIntoView;
  });

  it('al pasar de /login a la portada, el icono de la pestaña también es el del producto', async () => {
    const icono = Object.assign(document.createElement('link'), { rel: 'icon' });
    icono.setAttribute('href', 'data:image/svg+xml,gimnasio');
    document.head.append(icono);
    const ir = (ruta) => act(async () => {
      window.history.pushState(null, '', ruta);
      window.dispatchEvent(new PopStateEvent('popstate'));
    });
    try {
      abrir('/login');
      expect(await screen.findByText('Login de gimnasios')).toBeInTheDocument();
      expect(icono).toHaveAttribute('href', 'data:image/svg+xml,gimnasio');
      await ir('/');
      expect(document.title).toBe('SaasGym');
      expect(icono).toHaveAttribute('href', '/favicon.svg');
      await ir('/login');
      expect(icono).toHaveAttribute('href', 'data:image/svg+xml,gimnasio');
    } finally {
      icono.remove();
    }
  });

  it('/g/:slug trae la marca de ese gimnasio y no cambia la guardada', async () => {
    localStorage.setItem('saasgym_gym_slug', 'otro');
    localStorage.setItem('saasGym.settings', JSON.stringify({ gymName: 'Otro' }));
    abrir('/g/iron-norte');
    expect(await screen.findByText('Portada del gimnasio')).toBeInTheDocument();
    expect(document.title).toBe('Iron Norte');
    expect(slugsPedidos()).toEqual(['iron-norte']);
    expect(localStorage.getItem('saasgym_gym_slug')).toBe('otro');
    expect(JSON.parse(localStorage.getItem('saasGym.settings')).gymName).toBe('Otro');
  });

  it('un slug que no existe lo dice y deja volver', async () => {
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ codigo: 'GIMNASIO_NO_ENCONTRADO', detail: 'No existe' }), {
      status: 404, headers: { 'Content-Type': 'application/problem+json' },
    }));
    abrir('/g/no-existe');
    expect(await screen.findByRole('heading', { name: 'No encontramos ese gimnasio' })).toBeInTheDocument();
    expect(screen.getByText(/«no-existe»/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir a SaasGym' })).toHaveAttribute('href', '/');
  });

  it('si la consulta falla, se puede reintentar', async () => {
    fetchMock.mockImplementationOnce(async () => new Response('', { status: 500 }));
    abrir('/g/iron-norte');
    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar' }));
    expect(await screen.findByText('Portada del gimnasio')).toBeInTheDocument();
  });

  it('mientras el servidor arranca lo avisa en vez de dar un error', async () => {
    fetchMock.mockImplementation(async () => new Response('', { status: 503 }));
    abrir('/g/iron-norte');
    expect(await screen.findByText(/se está activando/)).toBeInTheDocument();
  });

  it.each(['/beneficios/comunidad', '/g/iron-norte/beneficios/comunidad'])('%s, que ya no existe, lleva a la página del gimnasio', async (ruta) => {
    localStorage.setItem('saasgym_gym_slug', 'iron-norte');
    abrir(ruta);
    expect(await screen.findByText('Portada del gimnasio')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/g/iron-norte');
  });

  it.each(['/login', '/registro'])('%s?gimnasio= muestra la marca de ese gimnasio', async (ruta) => {
    localStorage.setItem('saasgym_gym_slug', 'otro');
    abrir(`${ruta}?gimnasio=iron-norte`);
    await waitFor(() => expect(document.title).toBe('Iron Norte'));
    expect(slugsPedidos()).toEqual(['iron-norte']);
    expect(localStorage.getItem('saasgym_gym_slug')).toBe('otro');
  });
});
