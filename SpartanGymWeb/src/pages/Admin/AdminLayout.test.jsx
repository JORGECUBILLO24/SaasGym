import { useEffect } from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import AdminLayout from './AdminLayout';

const mocks = vi.hoisted(() => ({ rol: 'ROLE_ADMIN', modulos: null, mio: vi.fn() }));

vi.mock('../../services/api', () => ({
  authStorage: { getUser: () => ({ rol: mocks.rol }) },
  cerrarSesionServidor: vi.fn(),
  puestosApi: { mio: mocks.mio },
  fiscalApi: { activa: () => Promise.resolve({ activa: false }) },
  suscripcionApi: {
    modulos: () => (mocks.modulos ? Promise.resolve({ modulos: mocks.modulos }) : Promise.reject(new Error('sin conexión'))),
    aviso: () => Promise.resolve({ avisar: true, estado: 'POR_VENCER', enPrueba: false, venceEl: '2027-03-15', diasRestantes: 5, seSuspendeEl: '2027-03-19' }),
  },
  operacionApi: { perfil: () => Promise.resolve({ fotoUrl: '' }) },
  sucursalesApi: { listar: () => Promise.resolve([{ id: 's1', nombre: 'Centro' }, { id: 's2', nombre: 'Norte' }]) },
}));
vi.mock('../../utils/logosApp', () => ({ useLogosApp: () => ({ principal: '' }) }));
vi.mock('../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({}),
  obtenerNombreGimnasio: () => 'Iron Norte',
}));
vi.mock('../../components/ControlSesion', () => ({ default: () => null }));

const montajes = vi.fn();
const PaginaInicio = () => {
  useEffect(() => { montajes(window.localStorage.getItem('global_sucursal_id')); }, []);
  return <p>Página de inicio</p>;
};

const renderizar = (ruta = '/admin') => render(
  <MemoryRouter initialEntries={[ruta]}>
    <Routes>
      <Route path="/admin" element={<AdminLayout />}>
        <Route index element={<PaginaInicio />} />
        <Route path="socios" element={<p>Página de socios</p>} />
        <Route path="socios/registrar" element={<p>Registro</p>} />
        <Route path="perfil" element={<p>Página de perfil</p>} />
        <Route path="*" element={<p>Otra página</p>} />
      </Route>
    </Routes>
  </MemoryRouter>,
);

describe('navegación del panel de administración', () => {
  beforeEach(() => {
    mocks.rol = 'ROLE_ADMIN';
    mocks.modulos = null;
    mocks.mio.mockResolvedValue({ todo: true, puesto: null, permisos: [] });
    montajes.mockClear();
    window.localStorage.clear();
  });

  it('el menú solo trae lo que deja el puesto', async () => {
    mocks.mio.mockResolvedValue({ todo: false, puesto: 'Contabilidad', permisos: ['FINANZAS', 'HISTORIAL'] });
    renderizar();
    const menu = within(screen.getByRole('navigation'));
    expect(await menu.findByRole('link', { name: 'Historial' })).toHaveAttribute('href', '/admin/usuarios/historial');
    expect(menu.getByRole('link', { name: 'Finanzas' })).toBeInTheDocument();
    for (const nombre of ['Personal', 'Tienda', 'Cierre de caja', 'Mensajes', 'Configuración', 'Entrada QR']) {
      expect(menu.queryByRole('link', { name: nombre })).toBeNull();
    }
  });

  it.each([
    [[], []],
    [['TIENDA', 'REPORTES'], ['Tienda', 'Reportes']],
    [['RUTINAS', 'FINANZAS'], ['Rutinas', 'Finanzas']],
    [['FINANZAS', 'REPORTES'], ['Finanzas y reportes']],
  ])('con %j en el plan, el menú solo enseña eso y lo básico', async (modulos, visibles) => {
    mocks.modulos = modulos;
    renderizar();
    const menu = within(screen.getByRole('navigation', { name: 'Principal' }));
    const basicas = ['Inicio', 'Socios', 'Membresías', 'Entrada QR', 'Personal', 'Cierre de caja', 'Mensajes', 'Seguimiento', 'Clases', 'Configuración'];
    await waitFor(() => expect(menu.getAllByRole('link')).toHaveLength(basicas.length + visibles.length));
    const nombres = menu.getAllByRole('link').map((enlace) => enlace.textContent.trim());
    expect(nombres.filter((nombre) => !basicas.includes(nombre))).toEqual(visibles);
  });

  it('tiene trece opciones y ninguna repetida', () => {
    renderizar();
    const enlaces = within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link');

    expect(enlaces.map((enlace) => enlace.textContent.trim())).toEqual([
      'Inicio', 'Socios', 'Seguimiento', 'Membresías', 'Entrada QR', 'Clases', 'Rutinas',
      'Personal', 'Tienda', 'Cierre de caja', 'Finanzas y reportes', 'Mensajes', 'Configuración',
    ]);
    expect(new Set(enlaces.map((enlace) => enlace.getAttribute('href'))).size).toBe(13);
  });

  it('avisa al dueño que su suscripción está por vencer', async () => {
    renderizar();
    expect(await screen.findByText(/Tu suscripción vence el 15 mar 2027/)).toBeInTheDocument();
  });

  it.each([
    ['/admin/membresias/planes', 'Membresías'], ['/admin/membresias/renovaciones', 'Membresías'], ['/admin/membresias/transferencias', 'Membresías'],
    ['/admin/tienda/inventario', 'Tienda'], ['/admin/tienda/pedidos', 'Tienda'], ['/admin/configuracion/rachas', 'Configuración'],
    ['/admin/finanzas', 'Finanzas y reportes'], ['/admin/reportes', 'Finanzas y reportes'],
  ])('en %s queda marcado «%s»', (ruta, nombre) => {
    renderizar(ruta);
    const marcados = within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link', { current: 'page' });
    expect(marcados.map((enlace) => enlace.textContent.trim())).toEqual([nombre]);
  });

  it('al registrar a un socio sigue marcada la opción Socios', () => {
    renderizar('/admin/socios/registrar');
    const menu = screen.getByRole('navigation', { name: 'Principal' });
    expect(within(menu).getByRole('link', { name: 'Socios' })).toHaveAttribute('aria-current', 'page');
    expect(within(menu).getByRole('link', { name: 'Inicio' })).not.toHaveAttribute('aria-current');
  });

  it('la sucursal se elige en la barra superior del inicio y vuelve a pedir sus cifras', async () => {
    renderizar();
    fireEvent.change(await screen.findByLabelText('Sucursal que se muestra'), { target: { value: 's2' } });
    expect(montajes.mock.calls).toEqual([[null], ['s2']]);
  });

  it.each(['/admin', '/admin/finanzas', '/admin/reportes'])('en %s se puede elegir la sucursal', async (ruta) => {
    renderizar(ruta);
    expect(await screen.findByLabelText('Sucursal que se muestra')).toBeInTheDocument();
  });

  it('donde la sucursal no cambia nada, no se ofrece', async () => {
    window.localStorage.setItem('global_sucursal_id', 's2');
    renderizar('/admin/socios');
    expect(await screen.findByText('Página de socios')).toBeInTheDocument();
    expect(screen.queryByLabelText('Sucursal que se muestra')).not.toBeInTheDocument();
  });

  it('el perfil va en el menú del avatar', () => {
    renderizar();
    fireEvent.click(screen.getByRole('button', { name: 'Menú de la cuenta' }));
    fireEvent.click(within(screen.getByRole('menu', { name: 'Cuenta' })).getByRole('menuitem', { name: /Mi perfil/ }));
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
