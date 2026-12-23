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
    TODOS.filter((ruta) => ruta.endsWith('.css')).forEach((ruta) => {
      postcss.parse(fs.readFileSync(ruta, 'utf8')).walkDecls('font-size', (declaracion) => {
        const px = enPixeles(declaracion.value);
        if (px !== null && px < 12) chicos.push(`${corta(ruta)}:${declaracion.source.start.line} ${declaracion.value}`);
      });
    });
    TODOS.filter((ruta) => /\.(jsx|tsx)$/.test(ruta) && !/\.test\./.test(ruta)).forEach((ruta) => {
      fs.readFileSync(ruta, 'utf8').split('\n').forEach((linea, indice) => {
        for (const [clase, valor] of linea.matchAll(/text-\[([\d.]+(?:px|rem))\]/g)) {
          if (enPixeles(valor) < 12) chicos.push(`${corta(ruta)}:${indice + 1} ${clase}`);
        }
      });
    });
    expect(chicos).toEqual([]);
  });

  it('en tema claro, los fondos suaves llevan el color del gimnasio', () => {
    const fondos = [];
    css.walkDecls(/^background/, ({ parent, value }) => {
      if (parent.selector.includes('data-theme="light"') && parent.selector.includes('bg-[#2a0808]')) fondos.push(value);
    });
    expect(fondos.length).toBeGreaterThan(0);
    fondos.forEach((valor) => expect(valor).toContain('--accent'));
  });

  it('ningún icono va en blanco sin fondo de color: en tema claro no se vería', () => {
    const blancos = TODOS.filter((ruta) => ruta.endsWith('.jsx')).flatMap((ruta) => (
      (fs.readFileSync(ruta, 'utf8').match(/<[A-Z]\w* size=\{\d+\} className="[^"]*text-white\/\d+[^"]*"/g) || []).map((icono) => `${corta(ruta)} ${icono}`)
    ));
    expect(blancos).toEqual([]);
  });

  describe('bordes de los campos y efecto al pasar el mouse', () => {
    const TEMAS = ['app-theme', 'app-theme admin-theme', 'app-theme reception-theme'];
    // Clases reales de los campos; las de foco y mouse no deben pintar nada en reposo.
    const CAMPOS = [
      '<input class="border border-white/10 outline-none focus:border-red-600">',
      '<input class="campo-sistema border border-white/10 focus:border-red-600">',
      '<input class="border border-white/10 focus:border-white/30">',
      '<select class="sales-field"></select>',
      '<input class="finance-field">',
      '<textarea class="inventory-editor-input"></textarea>',
      '<button class="sfh-campo campo-sistema border focus:border-red-600"></button>',
      '<label class="sales-search-field"><input></label>',
      '<label class="finance-search-field"><input></label>',
    ];
    const poner = (html, tema) => {
      document.body.innerHTML = `<div class="${tema}">${html}</div>`;
      return document.body.firstElementChild.firstElementChild;
    };
    const coincide = (elemento, selector) => {
      try { return elemento.matches(selector); } catch { return false; }
    };
    const pintanBorde = (elemento) => {
      const encontradas = [];
      css.walkDecls(/^border(-color)?$/, (declaracion) => {
        if (coincide(elemento, declaracion.parent.selector)) encontradas.push(declaracion.value);
      });
      return encontradas;
    };

    it('en reposo ningún campo lleva el acento: su borde es el neutro', () => {
      TEMAS.forEach((tema) => CAMPOS.forEach((html) => {
        const bordes = pintanBorde(poner(html, tema));
        expect(bordes.filter((valor) => valor.includes('--accent')), html).toEqual([]);
        expect(bordes, html).toContain('var(--sp-borde-campo)');
      }));
    });

    it('un botón con el acento solo al pasar el mouse tampoco lo lleva en reposo, y el elegido sí', () => {
      TEMAS.forEach((tema) => {
        expect(pintanBorde(poner('<button class="border hover:border-red-600">x</button>', tema)).join()).not.toContain('--accent');
        expect(pintanBorde(poner('<button class="border border-red-600">x</button>', tema)).join()).toContain('--accent');
        expect(pintanBorde(poner('<button class="border-red-500/20">x</button>', tema)).join()).toContain('--accent');
      });
    });

    it('el campo con error usa aria-invalid y el rojo de error, y no se distingue solo por el tono', () => {
      TEMAS.forEach((tema) => CAMPOS.slice(0, 7).forEach((html) => {
        const campo = poner(html, tema);
        campo.setAttribute('aria-invalid', 'true');
        expect(pintanBorde(campo), html).toContain('var(--sp-rojo)');
        const sombras = [];
        css.walkDecls('box-shadow', (declaracion) => {
          if (declaracion.parent.selector.includes('aria-invalid') && coincide(campo, declaracion.parent.selector)) sombras.push(declaracion.value);
        });
        expect(sombras.join(), html).toContain('inset');
      }));
    });

    it('ninguna regla :hover apunta a contenedores que no se presionan', () => {
      const contenedores = ['article', 'section', 'form', 'div'].map((etiqueta) => (
        `<${etiqueta} class="tarjeta-sistema tarjeta-indicador report-card report-option rounded-2xl rounded-3xl border border-white/10"></${etiqueta}>`
      ));
      const encontradas = new Set();
      css.walkRules(/:hover/, (regla) => regla.selectors.filter((s) => s.includes(':hover')).forEach((selector) => {
        TEMAS.forEach((tema) => contenedores.forEach((html) => {
          if (coincide(poner(html, tema), selector.replaceAll(':hover', ''))) encontradas.add(selector);
        }));
      }));
      expect([...encontradas]).toEqual([]);
    });

    it('en las pantallas, el efecto del mouse va solo en lo que se presiona', () => {
      const sinAccion = [];
      TODOS.filter((ruta) => /\.(jsx|tsx)$/.test(ruta) && !/\.test\./.test(ruta)).forEach((ruta) => {
        const texto = fs.readFileSync(ruta, 'utf8');
        for (const [, etiqueta, atributos] of texto.matchAll(/<(article|section|form|div|li)\b((?:=>|[^<>])*)>/g)) {
          const efecto = /(?<![\w-])hover:(border|bg|shadow|scale|-?translate)[^\s"'`]*/.exec(atributos);
          if (efecto && !atributos.includes('onClick')) sinAccion.push(`${corta(ruta)} <${etiqueta}> ${efecto[0]}`);
        }
      });
      expect(sinAccion).toEqual([]);
    });
  });
});

describe('letra sobre el color del gimnasio', () => {
  const sobreAcento = /bg-(red-(600|700)|\\\[\\#e50914\\\])(?![\\/\d])/;
  // La plataforma no lleva la marca de ningún gimnasio: su azul es fijo.
  const hojas = TODOS.filter((ruta) => ruta.endsWith('.css') && !ruta.endsWith('plataforma.css'));

  it('nunca es blanca a la fuerza: sigue al contraste del color', () => {
    const blancas = [];
    for (const ruta of hojas) {
      postcss.parse(fs.readFileSync(ruta, 'utf8')).walkRules((regla) => {
        const declaraciones = regla.nodes.filter((nodo) => nodo.type === 'decl');
        const conAcento = sobreAcento.test(regla.selector)
          || declaraciones.some((d) => /^background(-color)?$/.test(d.prop) && d.value.startsWith('var(--accent-color'));
        const color = declaraciones.filter((d) => d.prop === 'color').at(-1)?.value;
        if (conAcento && /^(#fff(fff)?|white)\b/i.test(color || '')) blancas.push(`${corta(ruta)}: ${regla.selector.split('\n')[0]}`);
      });
    }
    expect(blancas).toEqual([]);
  });
});

