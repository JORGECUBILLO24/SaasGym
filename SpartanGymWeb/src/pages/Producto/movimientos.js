/**
 * Lo que se mueve al bajar por la portada. Cada regla dice qué elementos, dentro de qué sección, en qué
 * tramo y con qué cuadros. Solo `transform`, `opacity` y `clip-path`, para que vaya fluido.
 *
 * Tramos: `entra` va de que la sección asoma por abajo a que toca arriba; `cruza`, de que asoma a que sale;
 * `fija`, mientras una sección más alta que la pantalla está detenida.
 */
const flota = (baja, rueda) => [
  { transform: `translateY(${baja}) rotate(${-rueda}deg)` },
  { transform: `translateY(calc(-1 * ${baja})) rotate(${rueda}deg)` },
];
const llega = (dx, dy, rueda) => [{ transform: `translate(${dx},${dy}) rotate(${rueda}deg) scale(.5)` }, { transform: 'none' }];
const captura = (lado) => [
  { transform: `translateY(4rem) rotateX(9deg) rotateY(${lado * 24}deg) scale(.94)`, easing: 'ease-out' },
  { transform: 'none', offset: 0.46 },
  { transform: 'none', offset: 0.6, easing: 'ease-in' },
  { transform: `translateY(-3rem) rotateX(-5deg) rotateY(${lado * -9}deg)` },
];

export const MOVIMIENTOS = [
  // Los títulos se ensanchan al llegar, como la letra de los discos.
  { que: '.pg main section:not(.pg-peso) h2', tramo: 'cruza', hasta: 0.36, cuadros: [{ transform: 'scaleX(.8)', easing: 'ease-out' }, { transform: 'none' }] },

  // Inicio
  { que: '.pg-inicio .pg-fondo-mueve', en: '.pg-inicio', tramo: 'sale', cuadros: [{ transform: 'none' }, { transform: 'translateY(18vh) scale(1.08)' }] },
  { que: '.pg-inicio-texto', en: '.pg-inicio', tramo: 'sale', cuadros: [{ transform: 'none' }, { transform: 'translateY(-5rem)' }] },
  { que: '.pg-inicio .pg-captura', en: '.pg-inicio figure', tramo: 'cruza', hasta: 0.42, cuadros: [{ transform: 'rotateX(24deg) scale(.9)' }, { transform: 'none' }] },
  { que: '.pg-pesa--inicio', en: '.pg-inicio figure', tramo: 'cruza', cuadros: flota('9rem', 38) },
  { que: '.pg-pesa--inicio-socio', en: '.pg-inicio figure', tramo: 'cruza', cuadros: flota('7rem', -14) },
  { que: '.pg-pesa--inicio-cobro', en: '.pg-inicio figure', tramo: 'cruza', cuadros: flota('12rem', 16) },
  { que: '.pg-pesa--inicio-qr', en: '.pg-inicio figure', tramo: 'cruza', cuadros: flota('9rem', -12) },

  // La mancuerna: la sección se abre como una tarjeta, se detiene y enciende las tareas
  { que: '.pg-peso-fijo', en: '.pg-peso', tramo: 'entra', cuadros: [{ clipPath: 'inset(0 7% round 3rem)' }, { clipPath: 'inset(0 0% round 0rem)' }] },
  { que: '.pg-peso li', en: '.pg-peso', tramo: 'fija', alto: true, desde: (i) => i * 0.18 - 0.04, hasta: (i) => (i === 4 ? 1.2 : i * 0.18 + 0.24), cuadros: [
    { transform: 'none', opacity: 0.8 }, { transform: 'translateX(1rem) scale(1.16)', opacity: 1, offset: 0.3 },
    { transform: 'translateX(1rem) scale(1.16)', opacity: 1, offset: 0.7 }, { transform: 'none', opacity: 0.8 },
  ] },
  { que: '.pg-pesa--peso', en: '.pg-peso', tramo: 'cruza', cuadros: [{ transform: 'translate(-50%,-40%) scale(.8)' }, { transform: 'translate(-50%,-50%)', offset: 0.35 }, { transform: 'translate(-50%,-50%)', offset: 0.7 }, { transform: 'translate(-50%,-58%)' }] },
  { que: '.pg-orbita .pg-pesa', en: '.pg-peso', tramo: 'fija', alto: true, desde: (i) => i * 0.18 - 0.05, hasta: (i) => i * 0.18 + 0.07, cuadros: [
    { transform: 'scale(.2) rotate(-40deg)', opacity: 0 }, { transform: 'scale(1.14) rotate(6deg)', opacity: 1, offset: 0.7 }, { transform: 'none', opacity: 1 },
  ] },

  // Lo que cambia
  { que: '.pg-pesa--cambios', en: '.pg-banda', tramo: 'cruza', cuadros: flota('clamp(1.5rem,5vw,5rem)', -16) },
  { que: '.pg-cambios [role="row"]:not(.pg-cambios-titulos) p:last-child', tramo: 'cruza', desde: 0, hasta: 0.34, cuadros: [{ transform: 'translateX(clamp(1rem,6vw,6rem))', easing: 'ease-out' }, { transform: 'none' }] },

  // Franja
  { que: '.pg-franja .pg-fondo-mueve', en: '.pg-franja', tramo: 'cruza', cuadros: [{ transform: 'translateY(-10%) scale(1.12)' }, { transform: 'translateY(10%) scale(1)' }] },
  { que: '.pg-franja p', en: '.pg-franja', tramo: 'cruza', cuadros: [{ transform: 'translateY(6rem)' }, { transform: 'translateY(-6rem)' }] },

  // Funciones
  { que: '.pg-pesa--funciones', en: '.pg-funciones > h2', tramo: 'cruza', cuadros: flota('8rem', 20) },
  { que: '.pg-funcion:nth-of-type(odd) .pg-escena > .pg-captura', en: '.pg-carril', tramo: 'cruza', cuadros: captura(-1) },
  { que: '.pg-funcion:nth-of-type(even) .pg-escena > .pg-captura', en: '.pg-carril', tramo: 'cruza', cuadros: captura(1) },
  { que: '.pg-escena-foto', en: '.pg-carril', tramo: 'cruza', cuadros: [{ transform: 'translateY(-9%)' }, { transform: 'translateY(9%)' }] },
  { que: '.pg-pesa--funcion-1', en: '.pg-carril', tramo: 'cruza', cuadros: flota('4.5rem', -18) },
  { que: '.pg-pesa--funcion-2', en: '.pg-carril', tramo: 'cruza', cuadros: flota('8rem', 24) },

  // La app en uso
  { que: '.pg-telefono', en: '.pg-carril', tramo: 'cruza', alto: true, cuadros: [
    { transform: 'rotateX(16deg) rotateY(-68deg) scale(.8)', easing: 'ease-out' }, { transform: 'rotateY(-12deg)', offset: 0.34 }, { transform: 'rotateY(10deg)', offset: 0.5 },
    { transform: 'rotateY(-6deg)', offset: 0.68, easing: 'ease-in' }, { transform: 'rotateX(-8deg) rotateY(30deg) scale(.9)' },
  ] },
  { que: '.pg-pantalla--1', en: '.pg-carril', tramo: 'fija', alto: true, cuadros: [{ transform: 'none' }, { transform: 'none', offset: 0.3, easing: 'ease-in-out' }, { transform: 'translateX(-30%)', offset: 0.4 }, { transform: 'translateX(-30%)' }] },
  { que: '.pg-pantalla--2', en: '.pg-carril', tramo: 'fija', alto: true, cuadros: [{ transform: 'translateX(102%)' }, { transform: 'translateX(102%)', offset: 0.3, easing: 'ease-in-out' }, { transform: 'none', offset: 0.4 }, { transform: 'none', offset: 0.64, easing: 'ease-in-out' }, { transform: 'translateX(-30%)', offset: 0.74 }, { transform: 'translateX(-30%)' }] },
  { que: '.pg-pantallas > .pg-captura', en: '.pg-carril', tramo: 'fija', alto: true, cuadros: [{ transform: 'translateX(102%)' }, { transform: 'translateX(102%)', offset: 0.64, easing: 'ease-in-out' }, { transform: 'none', offset: 0.74 }, { transform: 'none' }] },
  { que: '.pg-toque', en: '.pg-carril', tramo: 'fija', alto: true, desde: (i) => 0.14 + i * 0.35, hasta: (i) => 0.32 + i * 0.35, cuadros: [
    { transform: 'scale(1.9)', opacity: 0 }, { transform: 'scale(1)', opacity: 1, offset: 0.45 }, { transform: 'scale(.7)', opacity: 1, offset: 0.65 }, { transform: 'scale(1.6)', opacity: 0 },
  ] },
  { que: '.pg-app li', en: '.pg-app .pg-carril', tramo: 'fija', alto: true, ancho: true, desde: (i) => i * 0.35 - 0.08, hasta: (i) => (i === 2 ? 1.3 : i * 0.35 + 0.36), cuadros: [
    { transform: 'none', opacity: 0.68 }, { transform: 'translateX(.875rem)', opacity: 1, offset: 0.2 }, { transform: 'translateX(.875rem)', opacity: 1, offset: 0.8 }, { transform: 'none', opacity: 0.68 },
  ] },

  { que: '.pg-cierre', tramo: 'entra', cuadros: [{ clipPath: 'inset(0 7% 0 7% round 3rem)' }, { clipPath: 'inset(0 0% 0 0% round 0rem)' }] },

  // Barra, preguntas y cierre
  { que: '.pg-disco-gira', en: '#como-empezar', tramo: 'cruza', cuadros: [{ transform: 'rotate(-150deg)' }, { transform: 'rotate(150deg)' }] },
  { que: '.pg-pesa--preguntas', en: '.pg-preguntas', tramo: 'cruza', cuadros: flota('9rem', 80) },
  { que: '.pg-cierre > img', en: '.pg-cierre', tramo: 'cruza', cuadros: [{ transform: 'translateY(-10%)' }, { transform: 'translateY(10%)' }] },
  ...[['-24vw', '14vh', -60], ['-22vw', '-16vh', -44], ['22vw', '18vh', 52], ['20vw', '-18vh', 46], ['9vw', '38vh', 80], ['-7vw', '-30vh', -70]].map(([dx, dy, rueda], i) => (
    { que: `.pg-pesa--cierre-${i + 1}`, en: '.pg-cierre', tramo: 'entra', desde: 0.1, hasta: 0.82, cuadros: llega(dx, dy, rueda).map((cuadro) => ({ ...cuadro, easing: 'ease-out' })) }
  )),
];
