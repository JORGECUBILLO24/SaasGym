import { render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';

const fetchMock = vi.fn();

// Cada página se cambia por su nombre: aquí solo importa a cuál se llega.
vi.mock('./pages/Home.jsx', () => ({ default: () => <p>Inicio público</p> }));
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
