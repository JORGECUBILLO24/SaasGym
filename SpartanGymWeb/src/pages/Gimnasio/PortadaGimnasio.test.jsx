import { act, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../../App?raw';
import { estiloDeMarca } from '../../utils/marcaGimnasio';
import fuente from './PortadaGimnasio?raw';
import PortadaGimnasio from './PortadaGimnasio';

const { listarDisponibles } = vi.hoisted(() => ({ listarDisponibles: vi.fn() }));
vi.mock('../../services/api', () => ({ sucursalesApi: { listarDisponibles }, imagenApi: (n) => `/imagenes/${n}`, configuracionApi: {} }));

const mostrar = async (configuracion = {}) => {
  const contexto = { slug: 'ejemplo', configuracion: { gymName: 'Gimnasio de Ejemplo', ...configuracion } };
  const vista = render(
    <MemoryRouter>
      <Routes><Route element={<Outlet context={contexto} />}><Route path="/" element={<PortadaGimnasio />} /></Route></Routes>
    </MemoryRouter>,
  );
  await act(async () => {});
  expect(listarDisponibles.mock.calls).toEqual([['ejemplo']]);
  return vista;
};

describe('página pública de un gimnasio', () => {
  beforeEach(() => { listarDisponibles.mockReset().mockResolvedValue([]); });

  it('dice qué gimnasio es y deja crear la cuenta en él', async () => {
    await mostrar();
    expect(screen.getByRole('heading', { level: 1, name: 'Entrena en Gimnasio de Ejemplo' })).toBeInTheDocument();
    // Cada uno está arriba y en el pie, y los dos llevan al mismo gimnasio.
    const destinos = (name) => screen.getAllByRole('link', { name }).map((enlace) => enlace.getAttribute('href'));
    expect(destinos('Crear cuenta')).toEqual(['/registro?gimnasio=ejemplo', '/registro?gimnasio=ejemplo']);
    expect(destinos('Acceso del personal')).toEqual(['/login?gimnasio=ejemplo', '/login?gimnasio=ejemplo']);
  });

  it('el pie lleva su nombre, sus datos y las tres páginas legales', async () => {
    await mostrar({ email: 'hola@ejemplo.com', phone: '+505 1111 2222' });
    const pie = within(screen.getByRole('contentinfo'));
    const enlaces = (name) => within(pie.getByRole('navigation', { name })).getAllByRole('link').map((e) => [e.textContent, e.getAttribute('href')]);
    expect(pie.getByText('Gimnasio de Ejemplo')).toBeInTheDocument();
    expect(enlaces('Contacto')).toEqual([['+505 1111 2222', 'tel:+50511112222'], ['hola@ejemplo.com', 'mailto:hola@ejemplo.com']]);
    expect(enlaces('Legal')).toEqual([['Privacidad', '/privacidad'], ['Términos', '/terminos'], ['Cookies', '/cookies']]);
    expect(pie.getByText(`© ${new Date().getFullYear()} Gimnasio de Ejemplo`)).toBeInTheDocument();
    expect(pie.getByRole('link', { name: 'Hecho con SaasGym' })).toHaveAttribute('href', '/');
  });

  it('cada enlace lleva a algo que existe', async () => {
    const { container } = await mostrar({ email: 'hola@ejemplo.com' });
    const rutas = [...App.matchAll(/path="(\/[^":]*)"/g)].map(([, ruta]) => ruta);
    screen.getAllByRole('link').map((e) => e.getAttribute('href')).forEach((destino) => {
      if (destino.startsWith('#')) expect(container.querySelector(destino), destino).not.toBeNull();
      else if (!destino.startsWith('mailto:')) expect(rutas, destino).toContain(destino.split('?')[0]);
    });
  });

  it('muestra el contacto que configuró el gimnasio', async () => {
    await mostrar({ email: 'hola@ejemplo.com', phone: '+505 1111 2222' });
    const contacto = within(screen.getByRole('region', { name: 'Contacto' }));
    expect(contacto.getByRole('link', { name: 'hola@ejemplo.com' })).toHaveAttribute('href', 'mailto:hola@ejemplo.com');
    expect(contacto.getByRole('link', { name: '+505 1111 2222' })).toHaveAttribute('href', 'tel:+50511112222');
  });

  it.each([
    ['sin configurar', {}],
    ['vacío', { email: '', phone: '' }],
    ['de relleno', { email: 'admin@spartangym.com', phone: '+505 0000 0000' }],
  ])('no deja hueco ni enlace cuando el contacto está %s', async (_caso, configuracion) => {
    await mostrar(configuracion);
    expect(screen.queryByText('Contacto')).not.toBeInTheDocument();
  });

  it('sin logo ni foto usa el nombre, sin imágenes ajenas', async () => {
    const { container } = await mostrar();
    expect(container.querySelector('img')).toBeNull();
    expect(fuente).not.toMatch(/imagenApi|spartan/i);
  });

  it('muestra su logo y su foto si los tiene', async () => {
    const { container } = await mostrar({ logoPrincipal: '/logo.png', logoPrincipalNombre: 'Gimnasio de Ejemplo', fondoLogin: '/foto.jpg' });
    expect(screen.getByRole('img', { name: 'Gimnasio de Ejemplo' })).toHaveAttribute('src', '/logo.png');
    expect(container.querySelector('.gx-foto')).toHaveAttribute('src', '/foto.jpg');
  });

  it('nombra las sucursales solo si hay varias', async () => {
    listarDisponibles.mockResolvedValue([{ id: '1', nombre: 'Centro' }, { id: '2', nombre: 'Norte' }]);
    await mostrar();
    expect(await screen.findByText('Norte')).toBeInTheDocument();
  });

  it('si las sucursales fallan, la página sigue', async () => {
    listarDisponibles.mockRejectedValue(new Error('sin red'));
    await mostrar();
    expect(screen.queryByText('Sucursales')).not.toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'Crear cuenta' })).not.toHaveLength(0);
  });

  it.each([['#facc15', '#000000'], ['#f8fafc', '#000000'], ['#1e1b4b', '#ffffff'], ['#e50914', '#ffffff']])(
    'sobre %s el texto va en %s', (accentColor, texto) => {
      expect(estiloDeMarca({ accentColor })['--accent-sobre']).toBe(texto);
    },
  );
});
