import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import Marco from './Marco';

const mostrar = () => render(
  <MemoryRouter>
    <Marco contacto={{ correo: '', whatsapp: '' }}>
      <section id="funciones" />
      <section id="preguntas" />
    </Marco>
  </MemoryRouter>,
);
const menu = () => within(screen.getByRole('navigation', { name: 'Secciones' }));
const bajarA = (y, cajas) => act(() => {
  window.scrollY = y;
  Object.entries(cajas).forEach(([id, [top, bottom]]) => {
    vi.spyOn(document.getElementById(id), 'getBoundingClientRect').mockReturnValue({ top, bottom });
  });
  window.dispatchEvent(new Event('scroll'));
});

describe('barra de las páginas del producto', () => {
  afterEach(() => { window.scrollY = 0; vi.restoreAllMocks(); });

  it('al bajar se hace más sólida y marca la sección que se lee', () => {
    mostrar();
    const barra = screen.getByRole('banner');
    expect(barra).toHaveAttribute('data-bajada', 'false');
    expect(menu().queryByRole('link', { current: true })).toBeNull();

    bajarA(900, { funciones: [-200, 700], preguntas: [700, 1200] });
    expect(barra).toHaveAttribute('data-bajada', 'true');
    expect(menu().getByRole('link', { current: true })).toHaveTextContent('Funciones');

    bajarA(1900, { funciones: [-1200, -300], preguntas: [-300, 200] });
    expect(menu().queryByRole('link', { current: true })).toBeNull();
  });

  it('el menú se cierra con Escape y al elegir', () => {
    mostrar();
    const boton = screen.getByRole('button', { name: 'Abrir menú' });
    fireEvent.click(boton);
    expect(boton).toHaveAttribute('aria-expanded', 'true');
    fireEvent.keyDown(menu().getByRole('link', { name: 'Preguntas' }), { key: 'Escape' });
    expect(boton).toHaveAttribute('aria-expanded', 'false');
    expect(boton).toHaveFocus();
    fireEvent.click(boton);
    fireEvent.click(menu().getByRole('link', { name: 'Cómo empezar' }));
    expect(boton).toHaveAttribute('aria-expanded', 'false');
  });

  it('lleva el logo, las secciones y la entrada', () => {
    mostrar();
    const barra = within(screen.getByRole('banner'));
    expect(barra.getByRole('link', { name: 'SaasGym, inicio' })).toHaveAttribute('href', '/');
    expect(menu().getAllByRole('link').map((enlace) => enlace.textContent)).toEqual(['Funciones', 'Cómo empezar', 'Preguntas']);
    expect(barra.getByRole('link', { name: 'Iniciar sesión' })).toHaveAttribute('href', '/login');
  });
});
