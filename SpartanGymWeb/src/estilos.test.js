import fs from 'node:fs';
import path from 'node:path';
import postcss from 'postcss';
import { describe, expect, it } from 'vitest';

const RAIZ = path.resolve('src');
const archivos = (carpeta) => fs.readdirSync(carpeta, { withFileTypes: true }).flatMap((entrada) => {
  const ruta = path.join(carpeta, entrada.name);
  return entrada.isDirectory() ? archivos(ruta) : [ruta];
});
const corta = (ruta) => path.relative(RAIZ, ruta).replaceAll('\\', '/');
const TODOS = archivos(RAIZ);
// La portada y el perfil del administrador tienen su propia rama.
const EN_OTRA_RAMA = ['pages/Home.jsx', 'pages/Home.css', 'pages/Admin/sub_pages/PerfilAdmin.jsx'];

const estaEnCapa = (nodo) => {
  for (let padre = nodo.parent; padre; padre = padre.parent) {
    if (padre.type === 'atrule' && padre.name === 'layer') return true;
  }
  return false;
};

const enPixeles = (valor) => {
  const partes = /^([\d.]+)(px|rem)$/.exec(valor.trim());
  return partes ? Number(partes[1]) * (partes[2] === 'rem' ? 16 : 1) : null;
};

describe('hojas de estilo', () => {
  const css = postcss.parse(fs.readFileSync(path.join(RAIZ, 'index.css'), 'utf8'));

  it('heredar la letra en botones y campos no le gana a text-xs ni a text-sm', () => {
    const sinCapa = [];
    css.walkDecls('font', (declaracion) => {
      if (/(^|,)\s*(button|input|select|textarea)\b/.test(declaracion.parent.selector) && !estaEnCapa(declaracion)) {
        sinCapa.push(declaracion.parent.selector);
      }
    });
    expect(sinCapa).toEqual([]);
  });

  it('en pantallas táctiles los campos miden 16 px, para que iPhone no haga zoom al enfocarlos', () => {
    const reglas = [];
    css.walkAtRules('media', (media) => {
      if (!media.params.includes('pointer:coarse') && !media.params.includes('pointer: coarse')) return;
      media.walkDecls('font-size', (declaracion) => {
        if (/input.*select.*textarea/.test(declaracion.parent.selector)) reglas.push(declaracion);
      });
    });
    expect(reglas).toHaveLength(1);
    expect(enPixeles(reglas[0].value)).toBeGreaterThanOrEqual(16);
    // Hay campos con letra propia (.sales-field, .finance-field…): sin !important esos le ganarían.
    expect(reglas[0].important).toBe(true);
  });

  it('ningún texto baja de 12 px', () => {
    const chicos = [];
    TODOS.filter((ruta) => ruta.endsWith('.css') && !EN_OTRA_RAMA.includes(corta(ruta))).forEach((ruta) => {
      postcss.parse(fs.readFileSync(ruta, 'utf8')).walkDecls('font-size', (declaracion) => {
        const px = enPixeles(declaracion.value);
        if (px !== null && px < 12) chicos.push(`${corta(ruta)}:${declaracion.source.start.line} ${declaracion.value}`);
      });
    });
    TODOS.filter((ruta) => /\.(jsx|tsx)$/.test(ruta) && !/\.test\./.test(ruta) && !EN_OTRA_RAMA.includes(corta(ruta))).forEach((ruta) => {
      fs.readFileSync(ruta, 'utf8').split('\n').forEach((linea, indice) => {
        for (const [clase, valor] of linea.matchAll(/text-\[([\d.]+(?:px|rem))\]/g)) {
          if (enPixeles(valor) < 12) chicos.push(`${corta(ruta)}:${indice + 1} ${clase}`);
        }
      });
    });
    expect(chicos).toEqual([]);
  });
});
