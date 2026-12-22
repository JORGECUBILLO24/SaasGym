import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import App from './App';

vi.mock('./pages/Admin/AdminLayout.jsx', async () => {
  const { Outlet } = await import('react-router-dom');
  return { default: () => <Outlet /> };
});
vi.mock('./pages/Admin/sub_pages/Socioadm.jsx', () => ({ default: () => <p>Registrar socio</p> }));
vi.mock('./pages/Admin/sub_pages/Sucursales.jsx', () => ({ default: () => <p>Pantalla de sucursales</p> }));
vi.mock('./pages/Admin/sub_pages/Horario.jsx', () => ({ default: () => <p>Pantalla de horario</p> }));
vi.mock('./pages/Admin/sub_pages/Rachas.jsx', () => ({ default: () => <p>Pantalla de rachas</p> }));

beforeEach(() => {
  localStorage.clear();
  localStorage.setItem('saasgym_user', JSON.stringify({ id: '1', email: 'cuenta@ejemplo.com', rol: 'ROLE_ADMIN' }));
  window.scrollTo = vi.fn();
  vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } })));
});

afterEach(() => vi.unstubAllGlobals());

it.each([
  ['/admin/registrar-socio', '/admin/socios/registrar', 'Registrar socio'],
  ['/admin/sucursales', '/admin/configuracion/sucursales', 'Pantalla de sucursales'],
  ['/admin/horario', '/admin/configuracion/horario', 'Pantalla de horario'],
  ['/admin/rachas', '/admin/configuracion/rachas', 'Pantalla de rachas'],
])('la dirección vieja %s lleva a %s', async (vieja, nueva, texto) => {
  window.history.replaceState(null, '', vieja);
  render(<App />);
  expect(await screen.findByText(texto)).toBeInTheDocument();
  expect(window.location.pathname).toBe(nueva);
});
