import { render, screen, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App?raw';
import Home from './Home';

const mostrar = (configuracion = {}) => {
  const contexto = { slug: 'ejemplo', configuracion: { gymName: 'Gimnasio de Ejemplo', ...configuracion } };
  const vista = render(
    <MemoryRouter>
      <Routes><Route element={<Outlet context={contexto} />}><Route path="/" element={<Home />} /></Route></Routes>
    </MemoryRouter>,
  );
  return { ...vista, pie: within(screen.getByRole('contentinfo')) };
};

describe('pie de la portada', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.stubGlobal('IntersectionObserver', class { observe() {} unobserve() {} disconnect() {} });
    vi.stubGlobal('matchMedia', () => ({ matches: true, addEventListener: () => {}, removeEventListener: () => {} }));
  });
  afterEach(() => vi.unstubAllGlobals());

  it('dice qué gimnasio es, qué ofrece y el año en curso', () => {
    const { pie } = mostrar();
    expect(pie.getByText(/entrenadores en sala/i)).toBeInTheDocument();
    expect(pie.getByText(`© ${new Date().getFullYear()} Gimnasio de Ejemplo. Todos los derechos reservados.`)).toBeInTheDocument();
  });

  it('cada enlace lleva a algo que existe', () => {
    const { container, pie } = mostrar();
    const rutas = [...App.matchAll(/path="(\/[^":]*)"/g)].map(([, ruta]) => ruta);
    const enlaces = pie.getAllByRole('link').map((enlace) => enlace.getAttribute('href'));

    expect(enlaces).toEqual(expect.arrayContaining(['#inicio', '#instalaciones', '#beneficios', '#fuerza', '#membresias', '/registro?gimnasio=ejemplo']));
    enlaces.forEach((destino) => {
      if (destino.startsWith('#')) expect(container.querySelector(destino), destino).not.toBeNull();
      else expect(rutas, destino).toContain(destino.split('?')[0]);
    });
  });

  it('da acceso al personal de los gimnasios', () => {
    const { pie } = mostrar();
    expect(pie.getByRole('link', { name: 'Acceso para gimnasios' })).toHaveAttribute('href', '/login?gimnasio=ejemplo');
  });

  it('muestra el contacto que configuró el gimnasio', () => {
    const { pie } = mostrar({ email: 'hola@ejemplo.com', phone: '+505 1111 2222' });
    expect(pie.getByRole('link', { name: 'hola@ejemplo.com' })).toHaveAttribute('href', 'mailto:hola@ejemplo.com');
    expect(pie.getByRole('link', { name: '+505 1111 2222' })).toHaveAttribute('href', 'tel:+50511112222');
  });

  it.each([
    ['sin configurar', {}],
    ['vacío', { email: '', phone: '' }],
    ['de relleno', { email: 'admin@spartangym.com', phone: '+505 0000 0000' }],
  ])('no inventa un contacto cuando está %s', (_caso, configuracion) => {
    const { pie } = mostrar(configuracion);
    expect(pie.queryByText('Contacto')).not.toBeInTheDocument();
    expect(pie.getAllByRole('link').filter((enlace) => /^(mailto|tel):/.test(enlace.getAttribute('href')))).toEqual([]);
  });
});
