import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Outlet } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';

// Cada pantalla se cambia por su nombre: aquí solo importa a cuál lleva cada dirección.
vi.mock('./pages/Admin/AdminLayout.jsx', () => ({ default: () => <Outlet /> }));
vi.mock('./pages/Recepcionista/RecepcionistaLayout.jsx', () => ({ default: () => <Outlet /> }));
vi.mock('./pages/Admin/sub_pages/Finanzas.jsx', () => ({ default: () => <p>Pantalla de Finanzas</p> }));
vi.mock('./pages/Admin/sub_pages/Reportes.jsx', () => ({ default: () => <p>Pantalla de Reportes</p> }));
vi.mock('./pages/Recepcionista/sub_pages/Pagos.jsx', () => ({
  default: ({ mostrarTransferencias = true, conBuscador = false, conFactura = false }) => (
    <>
      <p>Pantalla de Renovaciones</p>
      <p data-testid="opciones">{JSON.stringify({ mostrarTransferencias, conBuscador, conFactura })}</p>
    </>
  ),
}));
vi.mock('./pages/Admin/sub_pages/Membresias.jsx', () => ({ default: () => <p>Planes de administración</p> }));
vi.mock('./pages/Recepcionista/sub_pages/Membresia.jsx', () => ({ default: () => <p>Planes de recepción</p> }));
vi.mock('./pages/Admin/sub_pages/Inventario.jsx', () => ({ default: () => <p>Pantalla de Inventario</p> }));
vi.mock('./pages/Admin/sub_pages/VentaProductos.jsx', () => ({ default: () => <p>Ventas de administración</p> }));
vi.mock('./pages/Recepcionista/sub_pages/VentaProductos.jsx', () => ({ default: () => <p>Ventas de recepción</p> }));
vi.mock('./pages/TiendaPedidos.jsx', () => ({ default: () => <p>Lista de pedidos</p> }));
vi.mock('./components/TransferenciasPendientes.jsx', () => ({ default: () => <p>Lista de transferencias</p> }));

const abrir = (ruta, rol = 'ROLE_ADMIN') => {
  localStorage.setItem('saasgym_user', JSON.stringify({ id: '1', email: 'cuenta@ejemplo.com', rol }));
  window.history.replaceState(null, '', ruta);
  render(<App />);
};

beforeEach(() => {
  localStorage.clear();
  window.scrollTo = vi.fn();
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ gymName: 'Iron Norte' }), {
    status: 200, headers: { 'Content-Type': 'application/json' },
  })));
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('Finanzas es su propia pantalla', () => {
  it('/admin/finanzas se queda en Finanzas, sin las pestañas de Membresías', async () => {
    abrir('/admin/finanzas');

    expect(await screen.findByText('Pantalla de Finanzas')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/admin/finanzas');
    expect(screen.queryByRole('navigation', { name: 'Secciones de membresías' })).not.toBeInTheDocument();
  });

  it('Finanzas y Reportes son dos pestañas y cada una conserva su dirección', async () => {
    abrir('/admin/reportes');
    expect(await screen.findByText('Pantalla de Reportes')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/admin/reportes');

    await userEvent.click(screen.getByRole('link', { name: 'Finanzas' }));
    expect(await screen.findByText('Pantalla de Finanzas')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/admin/finanzas');
  });

  it('Membresías > Renovaciones solo renueva: no es la pantalla de Finanzas', async () => {
    abrir('/admin/membresias/renovaciones');

    expect(await screen.findByText('Pantalla de Renovaciones')).toBeInTheDocument();
    expect(screen.queryByText('Pantalla de Finanzas')).not.toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Secciones de membresías' })).toBeInTheDocument();
  });

  it.each([
    ['ROLE_ADMIN', '/admin/membresias/renovaciones', { mostrarTransferencias: false, conBuscador: true, conFactura: true }],
    ['ROLE_RECEPCIONISTA', '/recepcion/membresias/renovaciones', { mostrarTransferencias: false, conBuscador: false, conFactura: false }],
  ])('%s: Renovaciones lleva lo suyo', async (rol, ruta, opciones) => {
    abrir(ruta, rol);
    expect(JSON.parse((await screen.findByTestId('opciones')).textContent)).toEqual(opciones);
  });

  it('las pestañas de Membresías llevan cada una a lo suyo', async () => {
    abrir('/admin/membresias');
    expect(await screen.findByText('Planes de administración')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: 'Renovaciones' }));
    expect(await screen.findByText('Pantalla de Renovaciones')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/admin/membresias/renovaciones');

    await userEvent.click(screen.getByRole('link', { name: 'Transferencias por validar' }));
    expect(await screen.findByText('Lista de transferencias')).toBeInTheDocument();
    expect(window.location.pathname).toBe('/admin/membresias/transferencias');
  });
});

describe('las direcciones de antes siguen llevando al lugar correcto', () => {
  it.each([
    ['ROLE_ADMIN', '/admin/inventario', '/admin/tienda/inventario', 'Pantalla de Inventario'],
    ['ROLE_ADMIN', '/admin/ventas', '/admin/tienda/ventas', 'Ventas de administración'],
    ['ROLE_ADMIN', '/admin/tienda', '/admin/tienda/inventario', 'Pantalla de Inventario'],
    ['ROLE_ADMIN', '/admin/tienda/pedidos', '/admin/tienda/pedidos', 'Lista de pedidos'],
    ['ROLE_RECEPCIONISTA', '/recepcion/pagos', '/recepcion/membresias/renovaciones', 'Pantalla de Renovaciones'],
    ['ROLE_RECEPCIONISTA', '/recepcion/ventas', '/recepcion/tienda/ventas', 'Ventas de recepción'],
    ['ROLE_RECEPCIONISTA', '/recepcion/membresias', '/recepcion/membresias/planes', 'Planes de recepción'],
  ])('%s: %s lleva a %s', async (rol, ruta, destino, pantalla) => {
    abrir(ruta, rol);

    expect(await screen.findByText(pantalla)).toBeInTheDocument();
    expect(window.location.pathname).toBe(destino);
  });

  it('recepción no entra a las finanzas del gimnasio', async () => {
    abrir('/admin/finanzas', 'ROLE_RECEPCIONISTA');

    await vi.waitFor(() => expect(window.location.pathname).toBe('/recepcion'));
    expect(screen.queryByText('Pantalla de Finanzas')).not.toBeInTheDocument();
  });
});
