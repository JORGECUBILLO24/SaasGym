import { readFileSync } from 'node:fs';
import { cwd } from 'node:process';
import { render } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import SimboloMarca from './SimboloMarca';

const RAIZ = `${cwd()}/..`;
const leer = (ruta) => readFileSync(`${RAIZ}/${ruta}`, 'utf8');
const trazo = (texto) => texto.match(/(?:\sd|pathData)="(M12 16h8[^"]*)"/)?.[1];

describe('logo de SaasGym', () => {
  const original = leer('docs/marca/saasgym-simbolo.svg');

  it('es el mismo dibujo en la web, la API y la app', () => {
    const { container } = render(<SimboloMarca />);
    expect(trazo(original)).toBeTruthy();
    expect(container.querySelector('path')).toHaveAttribute('d', trazo(original));
    expect(container.querySelector('rect')).toHaveAttribute('fill', '#1f5cb8');
    [
      'docs/marca/saasgym-horizontal-fondo-claro.svg',
      'docs/marca/saasgym-horizontal-fondo-oscuro.svg',
      'SpartanGymWeb/public/favicon.svg',
      'SpartanGymAPI/src/main/resources/static/imagenes/logo-saasgym.svg',
      'SpartanGymAPI/src/main/resources/static/imagenes/logo-saasgym-horizontal.svg',
      'SpartanGymApp/app/src/main/res/drawable/ic_launcher_foreground.xml',
    ].forEach((copia) => expect(trazo(leer(copia)), copia).toBe(trazo(original)));
  });

  it('no queda rojo en los logos por defecto', () => {
    ['logo-saasgym.svg', 'logo-saasgym-horizontal.svg'].forEach((nombre) => {
      expect(leer(`SpartanGymAPI/src/main/resources/static/imagenes/${nombre}`)).not.toMatch(/#e50914/i);
    });
  });
});
