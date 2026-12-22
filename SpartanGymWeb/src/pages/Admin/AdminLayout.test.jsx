import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import AdminLayout from './AdminLayout';

const mocks = vi.hoisted(() => ({ rol: 'ROLE_ADMIN' }));

vi.mock('../../services/api', () => ({
  authStorage: { getUser: () => ({ rol: mocks.rol }) },
  cerrarSesionServidor: vi.fn(),
  suscripcionApi: { aviso: () => Promise.resolve({ avisar: true, estado: 'POR_VENCER', enPrueba: false, venceEl: '2027-03-15', diasRestantes: 5, seSuspendeEl: '2027-03-19' }) },
  operacionApi: { perfil: () => Promise.resolve({ fotoUrl: '' }) },
}));
vi.mock('../../utils/logosApp', () => ({ useLogosApp: () => ({ principal: '' }) }));
vi.mock('../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({}),
  obtenerNombreGimnasio: () => 'Iron Norte',
}));
vi.mock('../../components/ControlSesion', () => ({ default: () => null }));

const renderizar = (ruta = '/admin') => render(
  <MemoryRouter initialEntries={[ruta]}>
    <Routes>
      <Route path="/admin" element={<AdminLayout />}>
        <Route index element={<p>Inicio</p>} />
        <Route path="perfil" element={<p>Página de perfil</p>} />
        <Route path="*" element={<p>Otra página</p>} />
      </Route>
    </Routes>
  </MemoryRouter>,
);

describe('navegación del panel de administración', () => {
  beforeEach(() => {
    mocks.rol = 'ROLE_ADMIN';
  });

  it('agrupa el menú por áreas y ya no duplica opciones en «Accesos rápidos»', () => {
    renderizar();
    const menu = screen.getByRole('navigation');

    ['Socios', 'Equipo', 'Dinero', 'Comunicación'].forEach((grupo) => {
      expect(within(menu).getByText(grupo)).toBeInTheDocument();
    });
    expect(within(menu).getAllByText('Tienda').length).toBeGreaterThanOrEqual(2);
    expect(within(menu).queryByText('Accesos rápidos')).not.toBeInTheDocument();
    const enlaces = within(menu).getAllByRole('link').map((enlace) => enlace.getAttribute('href'));
    expect(new Set(enlaces).size).toBe(enlaces.length);
  });

  it('avisa al dueño que su suscripción está por vencer', async () => {
    renderizar();
    expect(await screen.findByText(/Tu suscripción vence el 15 mar 2027/)).toBeInTheDocument();
  });

  it('registrar socio y la validación QR tienen su propia entrada', () => {
    renderizar();
    const menu = screen.getByRole('navigation');
    expect(within(menu).getByRole('link', { name: 'Registrar socio' })).toHaveAttribute('href', '/admin/registrar-socio');
    expect(within(menu).getByRole('link', { name: 'Validación QR' })).toHaveAttribute('href', '/admin/check-in');
    expect(within(menu).getByRole('link', { name: 'Personal' })).toHaveAttribute('href', '/admin/usuarios');
  });

  it.each([
    ['/admin/membresias/planes', 'Membresías'], ['/admin/membresias/renovaciones', 'Membresías'], ['/admin/membresias/transferencias', 'Membresías'],
    ['/admin/tienda/inventario', 'Tienda'], ['/admin/tienda/pedidos', 'Tienda'], ['/admin/finanzas', 'Finanzas'],
  ])('en %s queda marcado «%s»', (ruta, nombre) => {
    renderizar(ruta);
    const marcados = within(screen.getByRole('navigation')).getAllByRole('link', { current: 'page' })
      .filter((enlace) => !/ir al inicio/.test(enlace.getAttribute('aria-label') || '')); // el logo
    expect(marcados.map((enlace) => enlace.textContent.trim())).toEqual([nombre]);
  });

  it('Finanzas se llama igual en el menú y en el encabezado', () => {
    renderizar('/admin/finanzas');
    expect(screen.queryByText('Reportes Financieros')).not.toBeInTheDocument();
    expect(screen.getAllByText('Finanzas').length).toBe(2);
  });

  it('perfil y configuración van en el menú del avatar, no en el lateral', () => {
    renderizar();
    const menu = screen.getByRole('navigation');
    expect(within(menu).queryByRole('link', { name: 'Mi perfil' })).not.toBeInTheDocument();
    expect(within(menu).queryByRole('link', { name: 'Configuración' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Menú de la cuenta' }));
    const cuenta = screen.getByRole('menu', { name: 'Cuenta' });
    expect(within(cuenta).getByRole('menuitem', { name: /Configuración/ })).toHaveAttribute('href', '/admin/configuracion');

    fireEvent.click(within(cuenta).getByRole('menuitem', { name: /Mi perfil/ }));
    expect(screen.getByText('Página de perfil')).toBeInTheDocument();
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
  });

  it('Escape cierra el menú de la cuenta', () => {
    renderizar();
    fireEvent.click(screen.getByRole('button', { name: 'Menú de la cuenta' }));
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
  });

  it.each(['ROLE_ADMIN', 'ROLE_SUPERADMIN'])('no tiene nada de la plataforma (%s)', (rol) => {
    mocks.rol = rol;
    renderizar();
    expect(screen.queryByText('Plataforma')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Gimnasios' })).not.toBeInTheDocument();
  });
});
