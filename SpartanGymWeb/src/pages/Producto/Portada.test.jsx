import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import App from '../../App?raw';

import { enlacesLegales } from '../../utils/marcaProducto';
import { CARGAS, FUNCIONES } from './contenido';
import Portada from './Portada';

const mostrar = (contacto) => render(<MemoryRouter><Portada contacto={contacto} /></MemoryRouter>);
const CONTACTO = { correo: 'hola@ejemplo.test', whatsapp: '505 5555 0100' };

describe('portada del producto', () => {
  it('cada enlace lleva a una página o a una sección que existe', () => {
    const { container } = mostrar(CONTACTO);
    const rutas = [...App.matchAll(/path="(\/[^":]*)"/g)].map(([, ruta]) => ruta);
    screen.getAllByRole('link').map((enlace) => enlace.getAttribute('href')).forEach((destino) => {
      if (/^(mailto:|https:\/\/wa\.me\/)/.test(destino)) return;
      const [ruta, seccion] = destino.split('#');
      expect(rutas, destino).toContain(ruta || '/');
      if (seccion) expect(container.querySelector(`#${seccion}`), destino).not.toBeNull();
    });
  });

  it('sin contacto no ofrece una demo, y en el pie el contacto se ve sin enlace', () => {
    mostrar({ correo: '', whatsapp: '' });
    expect(screen.queryByText('Pedir una demo')).not.toBeInTheDocument();
    expect(document.getElementById('contacto')).toBeNull();
    const soporte = within(screen.getByRole('navigation', { name: 'Soporte' }));
    ['Contacto', 'WhatsApp', 'Correo'].forEach((texto) => expect(soporte.getByText(texto)).toHaveClass('pie-apagado'));
    expect(soporte.getAllByRole('link').map((enlace) => enlace.textContent)).toEqual(['Preguntas frecuentes']);
  });

  it('con contacto se activan la demo y los enlaces del pie', () => {
    mostrar(CONTACTO);
    const pie = within(screen.getByRole('contentinfo'));
    expect(pie.getByRole('link', { name: 'Pedir una demo' }).getAttribute('href')).toMatch(/^https:\/\/wa\.me\/50555550100\?text=/);
    expect(pie.getByRole('link', { name: 'Contacto' })).toHaveAttribute('href', '/#contacto');
    expect(pie.getByRole('link', { name: 'WhatsApp' })).toHaveAttribute('href', 'https://wa.me/50555550100');
    expect(pie.getByRole('link', { name: 'Correo' })).toHaveAttribute('href', 'mailto:hola@ejemplo.test');
    expect(screen.getByRole('link', { name: 'hola@ejemplo.test' })).toHaveAttribute('href', 'mailto:hola@ejemplo.test');
  });

  it('con solo un medio, el otro sigue atenuado', () => {
    mostrar({ correo: 'hola@ejemplo.test', whatsapp: '' });
    const soporte = within(screen.getByRole('navigation', { name: 'Soporte' }));
    expect(soporte.getByRole('link', { name: 'Correo' })).toBeInTheDocument();
    expect(soporte.queryByRole('link', { name: 'WhatsApp' })).not.toBeInTheDocument();
  });

  it('el inicio lleva a las funciones y a cómo empezar, y la demo pasa a ser lo principal si hay contacto', () => {
    const botones = () => [...document.querySelectorAll('.pg-acciones a')].map((boton) => [boton.textContent.trim(), boton.classList.contains('pg-boton--borde')]);
    const { unmount } = mostrar({ correo: '', whatsapp: '' });
    expect(botones()).toEqual([['Ver funciones', false], ['Cómo empezar', true]]);
    unmount();
    mostrar(CONTACTO);
    expect(botones()).toEqual([['Pedir una demo', false], ['Ver funciones', true], ['Cómo empezar', true]]);
  });

  it('los títulos grandes cierran con punto, menos los que preguntan', () => {
    [CONTACTO, { correo: '', whatsapp: '' }].forEach((contacto) => {
      const { container, unmount } = mostrar(contacto);
      container.querySelectorAll('h1, main h2').forEach((titulo) => expect(titulo.textContent).toMatch(/^¿.*\?$|^[^¿].*[^.]\.$/));
      unmount();
    });
  });

  it('el pie tiene sus cuatro columnas, el año y cómo volver arriba', () => {
    mostrar();
    const pie = within(screen.getByRole('contentinfo'));
    const columnas = Object.fromEntries(pie.getAllByRole('navigation').map((nav) => [
      nav.getAttribute('aria-label'), within(nav).getAllByRole('listitem').map((punto) => punto.textContent),
    ]));
    expect(columnas).toEqual({
      Producto: ['Cómo funciona', 'Cómo empezar', 'App para Android', 'Iniciar sesión'],
      Funciones: ['Socios y membresías', 'Entrada con QR', 'Ventas e inventario', 'Rutinas'],
      Soporte: ['Preguntas frecuentes', 'Contacto', 'WhatsApp', 'Correo'],
      Legal: ['Privacidad', 'Términos y condiciones', 'Cookies'],
    });
    expect(within(pie.getByRole('navigation', { name: 'Legal' })).queryAllByRole('link')).toHaveLength(0);
    expect(pie.getByText(`© ${new Date().getFullYear()} SaasGym. Todos los derechos reservados.`)).toBeInTheDocument();
    expect(pie.getByRole('link', { name: 'Volver arriba' })).toBeInTheDocument();
  });

  it('al activar las legales, los pies reciben sus tres direcciones', () => {
    expect(enlacesLegales(true)).toEqual([['Privacidad', '/privacidad'], ['Términos y condiciones', '/terminos'], ['Cookies', '/cookies']]);
    expect(enlacesLegales(false).map(([, destino]) => destino)).toEqual([false, false, false]);
  });

  it('ninguna sección repite la foto de la anterior, y las de abajo cargan al llegar', () => {
    const { container } = mostrar();
    const fotos = [...container.querySelectorAll('.pg-fondo img, .pg-escena-foto, .pg-cierre > img')];
    expect(fotos).toHaveLength(FUNCIONES.length + 3);
    fotos.slice(1).forEach((foto, indice) => {
      expect(foto.src).not.toBe(fotos[indice].src);
      expect(foto).toHaveAttribute('loading', 'lazy');
    });
  });

  it('sin poder saber si la persona quiere movimiento, muestra fotos y no descarga videos', () => {
    const { container } = mostrar();
    expect(container.querySelector('video')).toBeNull();
    expect(screen.queryByRole('button', { name: /video de fondo/ })).not.toBeInTheDocument();
    expect(container.querySelector('.pg-barra')).toHaveAttribute('data-cargada', 'true');
  });

  it('las pesas son adorno: no se anuncian y las tareas se leen completas', () => {
    const { container } = mostrar();
    const pesas = [...container.querySelectorAll('.pg-pesa, .pg-peso-giro img')];
    expect(pesas.length).toBeGreaterThan(4);
    pesas.forEach((pesa) => {
      expect(pesa).toHaveAttribute('alt', '');
      expect(pesa).toHaveAttribute('loading', 'lazy');
    });
    expect(container.querySelectorAll('.pg-orbita .pg-pesa')).toHaveLength(CARGAS.length);
    const escena = within(screen.getByRole('region', { name: 'El peso lo carga el sistema.' }));
    expect(escena.getAllByRole('listitem').map((tarea) => tarea.textContent)).toEqual(CARGAS.map(({ titulo, texto }) => `${titulo} ${texto}`));
  });

  it('el teléfono tiene una pantalla por cada paso y solo se anuncia la última', () => {
    const { container } = mostrar();
    const app = container.querySelector('#app');
    expect(app.querySelectorAll('.pg-pantalla')).toHaveLength(app.querySelectorAll('li').length - 1);
    app.querySelectorAll('.pg-pantalla').forEach((pantalla) => expect(pantalla).toHaveAttribute('aria-hidden', 'true'));
    expect(within(app).getAllByRole('img', { name: /^La app en un teléfono/ }).length).toBeGreaterThan(0);
  });

  it('repetir el enlace de una sección vuelve a bajar a ella', () => {
    const bajar = vi.fn();
    Element.prototype.scrollIntoView = bajar;
    mostrar();
    const enlace = within(screen.getByRole('contentinfo')).getByRole('link', { name: 'Entrada con QR' });
    fireEvent.click(enlace);
    fireEvent.click(enlace);
    expect(bajar).toHaveBeenCalledTimes(2);
    delete Element.prototype.scrollIntoView;
  });
});
