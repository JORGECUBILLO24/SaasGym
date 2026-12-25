import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PlataformaLayout from './PlataformaLayout';

const mocks = vi.hoisted(() => ({ cerrarSesionServidor: vi.fn(), controlSesion: vi.fn() }));

vi.mock('../../services/api', () => ({
  authStorage: { getUser: () => ({ email: 'plataforma@ejemplo.com', rol: 'ROLE_SUPERADMIN' }) },
  cerrarSesionServidor: mocks.cerrarSesionServidor,
}));
vi.mock('../../components/ControlSesion', () => ({
  default: (props) => { mocks.controlSesion(props); return null; },
}));

const renderizar = (ruta = '/plataforma') => render(
  <MemoryRouter initialEntries={[ruta]}>
    <Routes>
      <Route path="/plataforma" element={<PlataformaLayout />}>
        <Route index element={<p>Lista de gimnasios</p>} />
        <Route path="planes" element={<p>Planes</p>} />
        <Route path="gimnasios/:id" element={<p>Detalle</p>} />
      </Route>
      <Route path="/plataforma/acceso" element={<p>Acceso de plataforma</p>} />
    </Routes>
  </MemoryRouter>,
);

describe('layout de la plataforma', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  it('lleva solo a lo suyo', () => {
    renderizar();
    const enlaces = screen.getAllByRole('link').map((enlace) => enlace.getAttribute('href'));
    expect(enlaces).toEqual(expect.arrayContaining(['/plataforma', '/plataforma/planes', '/plataforma/promociones', '/plataforma/pagina-principal', '/plataforma/registrar', '/plataforma/sistema', '/plataforma/cuenta']));
    expect(enlaces.filter((href) => /^\/(admin|recepcion)/.test(href))).toEqual([]);
    expect(screen.getByText('Lista de gimnasios')).toBeInTheDocument();
  });

  it('en el detalle de un gimnasio sigue marcado «Gimnasios»', () => {
    renderizar('/plataforma/gimnasios/g1');
    expect(screen.getByRole('link', { name: 'Gimnasios' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('link', { name: 'Registrar gimnasio' })).not.toHaveAttribute('aria-current');
  });

  it('en los planes solo queda marcado «Planes»', () => {
    renderizar('/plataforma/planes');
    expect(screen.getAllByRole('link', { current: 'page' }).map((enlace) => enlace.textContent)).toEqual(['Planes']);
  });

  it('tiene su propio color, que no es rojo ni el que otro gimnasio dejó en este navegador', () => {
    localStorage.setItem('saasGym.settings', JSON.stringify({ gymName: 'Iron Norte', accentColor: '#00ff00' }));
    const { container } = renderizar();
    expect(screen.queryByText(/Iron Norte/)).not.toBeInTheDocument();
    expect(container.firstChild.style.getPropertyValue('--accent-color')).toBe('#1f5cb8');
  });

  it('cerrar sesión, o cerrarla por inactividad, vuelve a la puerta de la plataforma', async () => {
    renderizar();
    expect(mocks.controlSesion).toHaveBeenCalledWith(expect.objectContaining({ rutaLogin: '/plataforma/acceso' }));
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar sesión' }));
    expect(await screen.findByText('Acceso de plataforma')).toBeInTheDocument();
    expect(mocks.cerrarSesionServidor).toHaveBeenCalledOnce();
  });
});
