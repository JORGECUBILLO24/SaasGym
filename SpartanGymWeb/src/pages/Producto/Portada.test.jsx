import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import App from '../../App?raw';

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

  it('sin contacto no ofrece una demo ni un contacto que no llevan a nada', () => {
    mostrar({ correo: '', whatsapp: '' });
    expect(screen.queryByText('Pedir una demo')).not.toBeInTheDocument();
    expect(screen.queryByText('Contacto')).not.toBeInTheDocument();
    expect(document.getElementById('contacto')).toBeNull();
  });

  it('con contacto aparecen la demo y el contacto, también en el pie', () => {
    mostrar(CONTACTO);
    const pie = within(screen.getByRole('contentinfo'));
    expect(pie.getByRole('link', { name: 'Pedir una demo' }).getAttribute('href')).toMatch(/^https:\/\/wa\.me\/50555550100\?text=/);
    expect(pie.getAllByRole('link', { name: 'Contacto' })).toHaveLength(2);
    expect(screen.getByRole('link', { name: 'hola@ejemplo.test' })).toHaveAttribute('href', 'mailto:hola@ejemplo.test');
  });

  it('el pie tiene las tres columnas, el año y los legales', () => {
    mostrar();
    const pie = within(screen.getByRole('contentinfo'));
    ['Producto', 'Cuenta', 'Ayuda'].forEach((titulo) => expect(pie.getByRole('navigation', { name: titulo })).toBeInTheDocument());
    expect(pie.getByText(`© ${new Date().getFullYear()} SaasGym`)).toBeInTheDocument();
    ['Privacidad', 'Términos', 'Cookies'].forEach((nombre) => expect(pie.getByRole('link', { name: nombre })).toBeInTheDocument());
  });

});
