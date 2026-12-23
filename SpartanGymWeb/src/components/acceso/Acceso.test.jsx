import { render, screen } from '@testing-library/react';
import { Mail } from 'lucide-react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { MARCA_PRODUCTO } from '../../utils/marcaAcceso';
import { CampoClave, CampoTexto, MarcoAcceso } from './Acceso';

describe('piezas de acceso', () => {
  it('la frase del panel cierra con el punto de la marca y explica la pantalla debajo', () => {
    const { container } = render(
      <MemoryRouter><MarcoAcceso marca={MARCA_PRODUCTO} titulo="Entrar" frase="Tu gimnasio" apoyo="Entra con tu cuenta." /></MemoryRouter>,
    );
    expect([...container.querySelectorAll('.acceso-frase > p')].map((linea) => linea.textContent)).toEqual(['Tu gimnasio.', 'Entra con tu cuenta.']);
  });

  it('los iconos adornan: el campo se sigue encontrando por su etiqueta', () => {
    const { container } = render(
      <>
        <CampoTexto etiqueta="Correo" icono={Mail} value="" onChange={() => {}} />
        <CampoTexto etiqueta="Ciudad" value="" onChange={() => {}} />
        <CampoClave etiqueta="Contraseña" value="" onChange={() => {}} />
      </>,
    );
    ['Correo', 'Ciudad', 'Contraseña'].forEach((nombre) => expect(screen.getByLabelText(nombre)).toBeInTheDocument());
    const iconos = [...container.querySelectorAll('.acceso-control > svg')];
    expect(iconos).toHaveLength(2);
    iconos.forEach((icono) => expect(icono).toHaveAttribute('aria-hidden', 'true'));
  });
});
