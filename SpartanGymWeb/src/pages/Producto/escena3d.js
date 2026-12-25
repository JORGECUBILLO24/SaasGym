import * as T from 'three';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js';

/**
 * La mancuerna y los cinco objetos en 3D, dibujados con código (los mismos modelos de docs/pesas-3d, con
 * menos detalle). Este archivo se descarga aparte, cuando la portada ya se ve.
 */
const VUELTA = Math.PI * 2;

/* ——— Texturas ——— */
let semilla = 7;
const azar = () => { semilla = (semilla * 16807) % 2147483647; return semilla / 2147483647; };
const lienzo = (ancho, alto, dibujar, color = true) => {
  const hoja = document.createElement('canvas');
  hoja.width = ancho;
  hoja.height = alto;
  dibujar(hoja.getContext('2d'), ancho, alto);
  const textura = new T.CanvasTexture(hoja);
  textura.anisotropy = 4;
  if (color) textura.colorSpace = T.SRGBColorSpace;
  return textura;
};
const caja = (g, x, y, w, h, r, color) => { g.fillStyle = color; g.beginPath(); g.roundRect(x, y, w, h, r); g.fill(); };
const pesita = (g, x, y, k) => {
  caja(g, x, y - 7 * k, 100 * k, 14 * k, 5 * k, '#fff');
  [[10, 58], [26, 84], [60, 84], [76, 58]].forEach(([a, h]) => caja(g, x + a * k, y - (h / 2) * k, 13 * k, h * k, 5 * k, '#fff'));
};
const LETRA = (peso, tamano) => `${peso} ${tamano}px Archivo, sans-serif`;

/* ——— Piezas comunes ——— */
const torno = (puntos, material, lados = 72) => new T.Mesh(new T.LatheGeometry(puntos.map((p) => new T.Vector2(...p)), lados), material);
const grupo = (...hijos) => { const g = new T.Group(); if (hijos.length) g.add(...hijos); return g; };
const plastico = (color, extra) => new T.MeshPhysicalMaterial({ color, roughness: 0.42, clearcoat: 0.4, clearcoatRoughness: 0.3, ...extra });
const losa = (w, h, r, fondo, bisel) => {
  const f = new T.Shape();
  const x = w / 2;
  const y = h / 2;
  f.moveTo(-x + r, -y); f.lineTo(x - r, -y); f.quadraticCurveTo(x, -y, x, -y + r); f.lineTo(x, y - r); f.quadraticCurveTo(x, y, x - r, y);
  f.lineTo(-x + r, y); f.quadraticCurveTo(-x, y, -x, y - r); f.lineTo(-x, -y + r); f.quadraticCurveTo(-x, -y, -x + r, -y);
  const g = new T.ExtrudeGeometry(f, { depth: fondo, bevelEnabled: true, bevelSize: bisel, bevelThickness: bisel, bevelSegments: 4, curveSegments: 12 });
  g.translate(0, 0, -fondo / 2);
  return g;
};
const enCirculo = (malla, cuantos, radio, y = 0) => {
  const o = new T.Object3D();
  for (let i = 0; i < cuantos; i += 1) {
    const a = (i / cuantos) * VUELTA;
    o.position.set(Math.cos(a) * radio, y, Math.sin(a) * radio);
    o.rotation.y = -a;
    o.updateMatrix();
    malla.setMatrixAt(i, o.matrix);
  }
  return malla;
};

const crearMateriales = () => {
  const ruido = lienzo(256, 256, (g, w, h) => {
    const d = g.createImageData(w, h);
    for (let i = 0; i < d.data.length; i += 4) { d.data.fill(118 + azar() * 50, i, i + 3); d.data[i + 3] = 255; }
    g.putImageData(d, 0, 0);
  }, false);
  ruido.wrapS = T.RepeatWrapping; ruido.wrapT = T.RepeatWrapping; ruido.repeat.set(5, 5);
  const rejilla = lienzo(64, 64, (g) => {
    g.fillStyle = '#888'; g.fillRect(0, 0, 64, 64); g.lineWidth = 9; g.strokeStyle = '#111';
    [1, -1].forEach((s) => { for (let k = -64; k <= 128; k += 32) { g.beginPath(); g.moveTo(k, s > 0 ? 0 : 64); g.lineTo(k + 64, s > 0 ? 64 : 0); g.stroke(); } });
  }, false);
  rejilla.wrapS = T.RepeatWrapping; rejilla.wrapT = T.RepeatWrapping; rejilla.repeat.set(12, 14);
  return {
    goma: new T.MeshPhysicalMaterial({ color: '#20252b', roughness: 0.52, metalness: 0.05, bumpMap: ruido, bumpScale: 0.6, clearcoat: 0.25, clearcoatRoughness: 0.45 }),
    azul: plastico('#1f62cc', { clearcoat: 0.5 }),
    cromo: new T.MeshStandardMaterial({ color: '#dfe5ec', roughness: 0.17, metalness: 1 }),
    agarre: new T.MeshStandardMaterial({ color: '#c3cbd4', roughness: 0.33, metalness: 1, bumpMap: rejilla, bumpScale: 3 }),
    oro: new T.MeshStandardMaterial({ color: '#f0b63f', roughness: 0.24, metalness: 1 }),
  };
};

/* ——— Modelos ——— */
const mancuerna = ({ goma, azul, cromo, agarre }) => {
  const R = 1.02;
  const L = 1.05;
  const esquinas = [...Array(6)].map((_, i) => [R * Math.cos((i * Math.PI) / 3), R * Math.sin((i * Math.PI) / 3)]);
  const entre = (u, v) => [u[0] + (v[0] - u[0]) * 0.2, u[1] + (v[1] - u[1]) * 0.2];
  const f = new T.Shape();
  esquinas.forEach((p, i) => {
    const e = entre(p, esquinas[(i + 5) % 6]);
    if (i) f.lineTo(...e); else f.moveTo(...e);
    f.quadraticCurveTo(...p, ...entre(p, esquinas[(i + 1) % 6]));
  });
  f.closePath();
  const cuerpo = new T.ExtrudeGeometry(f, { depth: L - 0.36, bevelEnabled: true, bevelSize: 0.18, bevelThickness: 0.18, bevelSegments: 7, curveSegments: 8 });
  cuerpo.translate(0, 0, 0.18);
  const rotulo = new T.MeshStandardMaterial({ transparent: true, roughness: 0.5, map: lienzo(256, 256, (g) => {
    g.fillStyle = '#eaf1fb'; g.textAlign = 'center'; g.textBaseline = 'middle';
    g.font = LETRA(900, 135); g.fillText('20', 128, 118); g.font = LETRA(800, 46); g.fillText('KG', 128, 200);
  }) });
  const eje = grupo();
  [1, -1].forEach((lado) => {
    const aro = torno([[0.6, 0], [0.63, 0.035], [0.7, 0.045], [0.74, 0.02], [0.75, -0.02]], azul);
    aro.rotation.x = Math.PI / 2; aro.position.z = L;
    const numero = new T.Mesh(new T.PlaneGeometry(0.98, 0.98), rotulo);
    numero.position.z = L + 0.012;
    const cuello = torno([[0.24, 0], [0.42, 0], [0.44, -0.02], [0.44, -0.1], [0.4, -0.14], [0.2, -0.14]], cromo);
    cuello.rotation.x = Math.PI / 2;
    const cabeza = grupo(new T.Mesh(cuerpo, goma), aro, numero, cuello);
    cabeza.position.z = 0.86;
    const mitad = grupo(cabeza);
    if (lado < 0) mitad.rotation.y = Math.PI;
    eje.add(mitad);
  });
  const perfil = [...Array(25)].map((_, i) => { const t = (i / 24) * 2 - 1; return [0.205 + 0.035 * Math.cos((t * Math.PI) / 2), t * 0.88]; });
  const barra = torno(perfil, agarre, 48);
  barra.rotation.x = Math.PI / 2;
  eje.add(barra);
  eje.rotation.y = Math.PI / 2;
  return grupo(eje);
};

const LADO = 21;
const crearQr = () => {
  const puntos = [...Array(LADO)].map(() => [...Array(LADO)].map(() => (azar() > 0.52 ? 1 : 0)));
  [[0, 0], [LADO - 7, 0], [0, LADO - 7]].forEach(([a, b]) => {
    for (let y = -1; y < 8; y += 1) for (let x = -1; x < 8; x += 1) {
      if (puntos[b + y]?.[a + x] === undefined) continue;
      const borde = x < 0 || y < 0 || x > 6 || y > 6;
      puntos[b + y][a + x] = !borde && (x === 0 || y === 0 || x === 6 || y === 6 || (x > 1 && x < 5 && y > 1 && y < 5)) ? 1 : 0;
    }
  });
  return puntos;
};

const credencial = (_, puntos) => {
  const frente = lienzo(1024, 644, (g, W, H) => {
    const d = g.createLinearGradient(0, 0, W, H);
    d.addColorStop(0, '#3f86f0'); d.addColorStop(0.55, '#1c57b8'); d.addColorStop(1, '#0c2a5c');
    g.scale(W / 1400, H / 880);
    g.fillStyle = d; g.beginPath(); g.roundRect(0, 0, 1400, 880, 70); g.fill();
    g.save(); g.clip(); g.globalAlpha = 0.1; g.fillStyle = '#fff';
    for (let i = 0; i < 5; i += 1) { g.beginPath(); g.moveTo(700 + i * 190, 0); g.lineTo(790 + i * 190, 0); g.lineTo(390 + i * 190, 880); g.lineTo(300 + i * 190, 880); g.fill(); }
    g.restore();
    pesita(g, 90, 140, 1.7);
    g.fillStyle = '#fff'; g.font = LETRA(900, 190); g.fillText('SOCIO', 84, 560);
    caja(g, 90, 650, 330, 104, 52, '#c9f5d9'); g.fillStyle = '#0c5a2e'; g.font = LETRA(800, 56); g.fillText('ACTIVO', 148, 722);
    caja(g, 1010, 90, 300, 300, 34, '#fff'); g.fillStyle = '#0c2a5c';
    const c = 250 / LADO;
    puntos.forEach((fila, y) => fila.forEach((v, x) => v && g.fillRect(1035 + x * c, 115 + y * c, c + 0.6, c + 0.6)));
    for (let i = 0; i < 4; i += 1) caja(g, 790 + i * 135, 690, 108, 20, 10, 'rgb(255 255 255 / .75)');
  });
  const cara = new T.Mesh(new T.PlaneGeometry(3.5, 2.2), new T.MeshPhysicalMaterial({ map: frente, transparent: true, roughness: 0.34, clearcoat: 0.8, clearcoatRoughness: 0.18 }));
  cara.position.z = 0.058;
  return grupo(new T.Mesh(losa(3.44, 2.14, 0.17, 0.05, 0.03), plastico('#2a68c9')), cara);
};

const monedas = ({ oro }) => {
  const perfil = [[0, 0.09], [0.8, 0.09], [0.84, 0.13], [0.96, 0.13], [1, 0.1], [1, -0.1], [0.96, -0.13], [0.84, -0.13], [0.8, -0.09], [0, -0.09]];
  const molde = torno(perfil, oro, 64).geometry;
  const estria = new T.BoxGeometry(0.02, 0.19, 0.03);
  const cara = new T.MeshStandardMaterial({ transparent: true, roughness: 0.5, metalness: 0.4, map: lienzo(256, 256, (g) => { g.fillStyle = '#7a4a06'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.font = LETRA(900, 115); g.fillText('C$', 128, 134); }) });
  const una = () => {
    const signo = new T.Mesh(new T.PlaneGeometry(1.6, 1.6), cara);
    signo.rotation.x = -Math.PI / 2; signo.position.y = 0.096;
    return grupo(new T.Mesh(molde, oro), enCirculo(new T.InstancedMesh(estria, oro, 90), 90, 1), signo);
  };
  const g = grupo();
  [[0, -0.95, 0, 0.1], [0.09, -0.68, 0.05, 0.9], [-0.05, -0.41, -0.04, 1.7], [0.06, -0.14, 0.03, 0.4]].forEach(([x, y, z, giro]) => { const m = una(); m.position.set(x, y, z); m.rotation.y = giro; g.add(m); });
  const parada = una();
  parada.rotation.set(1.18, 0, -0.32, 'ZXY'); parada.position.set(0.35, 1.12, 0.1);
  g.add(parada);
  return grupo(g);
};

const codigo = ({ azul }, puntos) => {
  const c = 0.142;
  const g = grupo(new T.Mesh(losa(3.5, 3.5, 0.42, 0.34, 0.09), plastico('#f1f5fa', { roughness: 0.35 })));
  const dado = new RoundedBoxGeometry(c * 0.97, c * 0.97, 0.3, 1, 0.02);
  const esOjo = (x, y) => (x < 7 && y < 7) || (x > 13 && y < 7) || (x < 7 && y > 13);
  const todos = puntos.flatMap((fila, y) => fila.flatMap((v, x) => (v ? [[x, y]] : [])));
  [[azul, true], [plastico('#141a22'), false]].forEach(([material, ojo]) => {
    const lista = todos.filter((p) => esOjo(...p) === ojo);
    const malla = new T.InstancedMesh(dado, material, lista.length);
    const m = new T.Matrix4();
    lista.forEach(([x, y], i) => malla.setMatrixAt(i, m.makeTranslation((x - 10) * c, (10 - y) * c, ojo ? 0.4 : 0.34)));
    g.add(malla);
  });
  return grupo(g);
};

const tarro = ({ goma }) => {
  const etiqueta = lienzo(1600, 600, (g, W, H) => {
    const d = g.createLinearGradient(0, 0, 0, H);
    d.addColorStop(0, '#2f74de'); d.addColorStop(1, '#123f8a');
    g.fillStyle = d; g.fillRect(0, 0, W, H);
    g.fillStyle = 'rgb(255 255 255 / .14)';
    for (let i = 0; i < 9; i += 1) { g.beginPath(); g.moveTo(i * 200, 0); g.lineTo(i * 200 + 60, 0); g.lineTo(i * 200 - 140, H); g.lineTo(i * 200 - 200, H); g.fill(); }
    // El dibujo va dos veces, para que se lea desde los dos lados.
    [W / 4, (W * 3) / 4].forEach((x) => {
      g.fillStyle = '#fff'; g.textAlign = 'center';
      g.font = LETRA(900, 82); g.fillText('PROTEÍNA', x, 335); g.font = LETRA(700, 42); g.fillText('VAINILLA · 1 KG', x, 408);
      pesita(g, x - 56, 150, 1.12);
    });
  });
  const faja = new T.Mesh(new T.CylinderGeometry(1.228, 1.228, 1.55, 72, 1, true, -Math.PI / 2, VUELTA), new T.MeshPhysicalMaterial({ map: etiqueta, roughness: 0.4, clearcoat: 0.5 }));
  faja.position.y = -0.2;
  return grupo(
    torno([[0, -1.3], [1.12, -1.3], [1.2, -1.24], [1.22, -1.15], [1.22, 0.85], [1.17, 0.98], [1.02, 1.05]], plastico('#15191f', { roughness: 0.36 })),
    faja,
    torno([[1.12, 1], [1.2, 1.02], [1.22, 1.08], [1.22, 1.48], [1.16, 1.56], [1, 1.58], [0.96, 1.54], [0, 1.54]], goma),
    enCirculo(new T.InstancedMesh(new T.BoxGeometry(0.03, 0.36, 0.05), goma, 72), 72, 1.225, 1.28),
  );
};

const cronometro = ({ goma, azul, cromo }) => {
  const g = grupo();
  const aro = torno([[0, -0.24], [1.3, -0.24], [1.46, -0.16], [1.52, 0], [1.46, 0.2], [1.36, 0.27], [1.27, 0.27], [1.22, 0.17], [0, 0.17]], cromo, 96);
  aro.rotation.x = Math.PI / 2;
  const cara = new T.Mesh(new T.CircleGeometry(1.235, 72), new T.MeshPhysicalMaterial({ roughness: 0.4, clearcoat: 0.9, clearcoatRoughness: 0.08, map: lienzo(512, 512, (c) => {
    c.scale(0.5, 0.5);
    c.fillStyle = '#f6f9fc'; c.beginPath(); c.arc(512, 512, 512, 0, 7); c.fill(); c.translate(512, 512);
    for (let i = 0; i < 60; i += 1) { c.save(); c.rotate((i * Math.PI) / 30); caja(c, i % 5 ? -4 : -9, -480, i % 5 ? 8 : 18, i % 5 ? 34 : 62, 4, i % 5 ? '#7b8896' : '#10161d'); c.restore(); }
    c.fillStyle = '#10161d'; c.textAlign = 'center'; c.textBaseline = 'middle'; c.font = LETRA(900, 120);
    [['60', 0, -345], ['15', 325, 0], ['30', 0, 350], ['45', -325, 0]].forEach((p) => c.fillText(...p));
  }) }));
  cara.position.z = 0.18;
  const aguja = new T.Mesh(new T.BoxGeometry(0.06, 1.15, 0.03), azul);
  aguja.geometry.translate(0, 0.4, 0); aguja.position.z = 0.23;
  const cuello = torno([[0.17, 0], [0.17, 0.3]], cromo, 32);
  const boton = torno([[0.27, 0.28], [0.3, 0.32], [0.3, 0.55], [0.26, 0.6], [0, 0.6]], azul, 40);
  cuello.position.y = 1.46; boton.position.y = 1.46;
  g.add(aro, cara, aguja, cuello, boton);
  [-1, 1].forEach((s) => {
    const b = grupo(torno([[0.11, 0], [0.11, 0.2]], cromo, 24), torno([[0.18, 0.18], [0.2, 0.21], [0.2, 0.36], [0.16, 0.4], [0, 0.4]], goma, 32));
    b.position.set(s * 1.06, 1.06, 0); b.rotation.z = (-s * Math.PI) / 4;
    g.add(b);
  });
  g.position.y = -0.25;
  const fuera = grupo(g);
  fuera.userData.aguja = aguja;
  return fuera;
};

/** Qué modelo es cada objeto, cuánto mide de ancho en su propio mundo y cómo se para. El orden es el de CARGAS. */
const MODELOS = {
  mancuerna: { hacer: mancuerna, ancho: 3.7 },
  credencial: { hacer: credencial, ancho: 3.6, pose: [0.2, -0.35, 0.1] },
  monedas: { hacer: monedas, ancho: 2.5, pose: [0.45, 0.3, -0.08] },
  qr: { hacer: codigo, ancho: 3.9, pose: [-0.2, 0.45, 0.08] },
  tarro: { hacer: tarro, ancho: 2.8, pose: [0.25, 0.1, -0.12] },
  cronometro: { hacer: cronometro, ancho: 3.2, pose: [0.08, -0.35, -0.12] },
};

const mezcla = (a, b, t) => a + (b - a) * t;
const acotar = (v) => Math.min(1, Math.max(0, v));
const suavizar = (t) => t * t * (3 - 2 * t);
/** Llega, se pasa un poco y vuelve. */
const rebote = (t) => (t <= 0 ? 0 : t >= 1 ? 1 : 1 + 2.4 * (t - 1) ** 3 + 1.4 * (t - 1) ** 2);
const respiro = () => new Promise((seguir) => { setTimeout(seguir, 0); });

/** Lo más que puede tardar un dibujo, en milisegundos, para que quede tiempo para el resto de la página. */
const CUADRO = 11;
/** Más lejos que esto entre dos paradas, no cruza la página por encima del texto: sale y entra por el borde. */
const TRAMO_LARGO = 1.3;

/**
 * Entre qué paradas va un objeto y qué tanto le falta. `alturas` es el centro de cada parada en la pantalla,
 * en pantallas: 0 arriba y 1 abajo. Empieza a llegar a la siguiente cuando esta asoma por abajo.
 */
export const ubicar = (alturas) => {
  let a = 0;
  alturas.forEach((y, i) => { if (y <= 1.15) a = i; });
  return {
    desde: a > 0 && alturas[a] - alturas[a - 1] < TRAMO_LARGO ? a - 1 : -1,
    hacia: a,
    avance: suavizar(acotar((1.15 - alturas[a]) / 0.5)),
  };
};

/**
 * Una sola escena sobre toda la portada. Cada `.pg-pesa` de la página es una parada: el modelo de su tipo
 * viaja de una a otra al bajar. Devuelve la función que la quita, o null si el equipo no puede con ella:
 * entonces quedan las imágenes, que ya están en esos mismos lugares.
 */
export const crearEscena = async (raiz, vigente) => {
  const canvas = document.createElement('canvas');
  canvas.className = 'pg-objetos';
  canvas.setAttribute('aria-hidden', 'true');
  let render;
  try {
    render = new T.WebGLRenderer({ canvas, antialias: true, alpha: true, failIfMajorPerformanceCaveat: true, powerPreference: 'high-performance' });
  } catch {
    return null;
  }
  await document.fonts?.load('900 40px Archivo').catch(() => {});
  render.toneMapping = T.ACESFilmicToneMapping;
  const escena = new T.Scene();
  const ambiente = new T.PMREMGenerator(render);
  escena.environment = ambiente.fromScene(new RoomEnvironment(), 0.03).texture;
  escena.environmentIntensity = 0.75;
  ambiente.dispose();
  [['#ffffff', 2.6, 3, 5, 4], ['#ffffff', 2.4, -5, 2, -4], ['#ffffff', 1.6, 5, -1, -4]].forEach(([color, fuerza, ...donde]) => {
    const luz = new T.DirectionalLight(color, fuerza);
    luz.position.set(...donde);
    escena.add(luz);
  });
  const camara = new T.PerspectiveCamera(26, 1, 0.1, 60);
  camara.position.z = 14;

  // Uno por turno, para no trabar la página mientras se arman.
  const materiales = crearMateriales();
  const puntos = crearQr();
  const piezas = [];
  for (const [tipo, { hacer, ancho, pose = [0, 0, 0] }] of Object.entries(MODELOS)) {
    await respiro();
    const modelo = hacer(materiales, puntos);
    const cuerpo = grupo(modelo);
    escena.add(cuerpo);
    piezas.push({
      tipo, ancho, pose, modelo, cuerpo, x: 0, y: 0, talla: 0, nueva: true,
      paradas: [...raiz.querySelectorAll(`.pg-pesa[data-tipo="${tipo}"]`)].map((nodo) => ({ nodo, orbita: Boolean(nodo.closest('.pg-orbita')) })),
    });
  }
  const pesa = piezas[0];
  const seccion = raiz.querySelector('.pg-peso');
  const centroPeso = seccion.querySelector('.pg-pesa--peso');
  const mango = seccion.querySelector('.pg-mango');

  let W = 1;
  let H = 1;
  let angosta = false;
  let nitidez = Math.min(window.devicePixelRatio || 1, 1.5);
  const medir = () => {
    W = document.documentElement.clientWidth;
    H = window.innerHeight;
    angosta = W < 860;
    render.setPixelRatio(nitidez);
    render.setSize(W, H, false);
    camara.aspect = W / H;
    camara.updateProjectionMatrix();
  };

  const raton = { x: 0, y: 0 };
  let px = 0;
  let py = 0;
  let giro = 0;
  let impulso = 0;
  let tiempo = 0;
  let bajado = window.scrollY;
  let hayAlgo = true;

  const centro = (nodo) => { const r = nodo.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2, talla: nodo.offsetWidth }; };

  /** A dónde va una pieza ahora mismo, en píxeles de la pantalla. */
  const destino = (pieza) => {
    const paradas = pieza.paradas.filter(({ nodo }) => nodo.offsetWidth).map((parada) => ({ ...centro(parada.nodo), orbita: parada.orbita }));
    if (!paradas.length) return null;
    const { desde, hacia, avance } = ubicar(paradas.map(({ y }) => y / H));
    const meta = paradas[hacia];
    // La primera parada no tiene viaje: ya está ahí al abrir la página.
    if (hacia === 0 && !meta.orbita) return meta;
    const lado = meta.x < W / 2 ? -1 : 1;
    const salida = desde >= 0 ? paradas[desde] : { x: lado < 0 ? -meta.talla : W + meta.talla, y: meta.y, talla: meta.talla };
    return { ...meta, salida, avance };
  };

  const colocar = (dt) => {
    const mundo = (2 * Math.tan((camara.fov * Math.PI) / 360) * camara.position.z) / H;
    const seguir = 1 - Math.exp(-dt / 0.085);
    px = mezcla(px, raton.x, seguir * 0.4);
    py = mezcla(py, raton.y, seguir * 0.4);
    tiempo += dt;
    // Lo que se baja la hace rodar, y con el impulso sigue un poco más.
    const salto = window.scrollY - bajado;
    bajado = window.scrollY;
    if (Math.abs(salto) < H) impulso += (salto / H) * 1.5;
    impulso = Math.max(-7, Math.min(7, impulso)) * Math.exp(-dt / 0.6);
    giro += impulso * dt;

    const marco = seccion.getBoundingClientRect();
    const fija = marco.height > H * 1.3;
    const avancePeso = acotar(fija ? -marco.top / (marco.height - H) : (H - marco.top) / (H + marco.height));
    const paso = avancePeso * 5.4;
    const foco = centro(centroPeso);
    const u = foco.talla / pesa.ancho;
    // La órbita cabe entre la mancuerna y el borde de la pantalla.
    const ancha = Math.max(1.5, Math.min(2.6, (W - foco.x) / u - 0.75));
    hayAlgo = false;

    piezas.forEach((pieza, n) => {
      const { cuerpo, modelo, pose } = pieza;
      const d = destino(pieza);
      if (!d) { cuerpo.visible = false; return; }
      let { x, y, talla } = d;
      let z = 0;
      let nace = 1;
      const i = n - 1;
      if (d.orbita) {
        const turno = rebote(acotar((paso - i + 0.35) / 0.55));
        // Las que venían sueltas del inicio se meten en la mancuerna antes de su turno.
        if (turno <= 0) {
          if (!d.salida || d.salida.x < 0 || d.salida.x > W || d.avance >= 1) { cuerpo.visible = false; pieza.nueva = true; return; }
          x = mezcla(d.salida.x, foco.x, d.avance);
          y = mezcla(d.salida.y, foco.y, d.avance);
          talla = d.salida.talla;
          nace = 1 - d.avance;
        } else {
          // En su turno sale de la órbita, se acerca a quien mira y vuelve a su sitio.
          const cerca = acotar(1 - Math.abs(paso - i - 0.55) / 0.75) ** 0.7;
          const a = -2.3 + (i / 5) * VUELTA + avancePeso * 1.5 + tiempo * 0.1;
          const lado = i % 2 ? 1 : -1;
          x = foco.x + mezcla(Math.cos(a) * ancha, lado * (angosta ? 1.35 : 1.6), cerca) * u;
          y = foco.y - mezcla(Math.sin(a) * (angosta ? 1.65 : 1.9), -1.05, cerca) * u;
          // Pasa por delante de la mancuerna, nunca a través.
          z = (0.9 + Math.sin(a * 2 + i) * 0.4 + 2.1 * cerca ** 0.35) * u * mundo;
          talla = u * [1.75, 1.35, 1.6, 1.4, 1.5][i] * mezcla(1, 1.2, cerca);
          nace = turno;
        }
      } else if (d.salida) {
        x = mezcla(d.salida.x, d.x, d.avance);
        y = mezcla(d.salida.y, d.y, d.avance);
        talla = mezcla(d.salida.talla, d.talla, d.avance);
      }
      // Tiene peso: sigue a su lugar con un poco de retraso. Un salto de sección no se persigue.
      const t = pieza.nueva || Math.abs(y - pieza.y) > H ? 1 : seguir;
      pieza.x = mezcla(pieza.x, x, t);
      pieza.y = mezcla(pieza.y, y, t);
      pieza.talla = mezcla(pieza.talla, talla, t);
      pieza.nueva = false;
      const radio = pieza.talla;
      cuerpo.visible = nace > 0.02 && pieza.y > -radio && pieza.y < H + radio && pieza.x > -radio && pieza.x < W + radio;
      if (!cuerpo.visible) return;
      hayAlgo = true;
      const cercania = 1 + n * 0.25;
      cuerpo.position.set((pieza.x - W / 2) * mundo + px * 0.06 * cercania, (H / 2 - pieza.y) * mundo + Math.sin(tiempo * 1.1 + n * 1.7) * 0.045 - py * 0.05 * cercania, z);
      cuerpo.scale.setScalar(Math.max(0.001, (pieza.talla / pieza.ancho) * mundo * nace));
      if (!n) {
        modelo.rotation.set(0.32 + py * 0.16 + Math.sin(tiempo * 0.7) * 0.05, 0.5 - (window.scrollY / H) * 1.1 - tiempo * 0.16 - giro + px * 0.3, -0.2 + Math.sin(tiempo * 0.5) * 0.04, 'ZXY');
        return;
      }
      modelo.rotation.set(pose[0] + Math.sin(tiempo * 0.8 + n) * 0.09 - impulso * 0.07, pose[1] + Math.sin(tiempo * 0.55 + n * 2) * 0.26 + (1 - Math.min(1, nace)) * 4 + (d.salida && !d.orbita ? (1 - d.avance) * 5 : 0), pose[2] + impulso * 0.03, 'XYZ');
      if (modelo.userData.aguja) modelo.userData.aguja.rotation.z = -tiempo * 0.9;
    });
  };

  let cuadro = 0;
  let antes = 0;
  let lentos = 0;
  let medidos = 0;
  let limpio = false;
  let quitar;
  const pintar = (ahora) => {
    cuadro = requestAnimationFrame(pintar);
    const dt = antes ? (ahora - antes) / 1000 : 0.016;
    antes = ahora;
    colocar(Math.min(dt, 0.05));
    // Sin nada a la vista no se dibuja, salvo una vez para borrar lo último.
    if (!hayAlgo && limpio) return;
    limpio = !hayAlgo;
    render.render(escena, camara);
    // Si el equipo no da, primero baja la nitidez y, si ni así, vuelven las imágenes.
    if (dt < 0.25) { medidos += 1; if (dt > 0.034) lentos += 1; }
    if (medidos < 45) return;
    const lenta = lentos > 25;
    medidos = 0;
    lentos = 0;
    if (!lenta) return;
    if (nitidez <= 1) { quitar(); return; }
    nitidez = 1;
    medir();
  };

  // Arrastrar de lado la hace girar; hacia arriba y abajo se sigue bajando por la página.
  let dedo = null;
  const eventos = [
    [mango, 'pointerdown', (e) => { dedo = e.clientX; mango.setPointerCapture(e.pointerId); }],
    [mango, 'pointermove', (e) => {
      if (dedo === null) return;
      const d = e.clientX - dedo;
      dedo = e.clientX;
      giro -= d * 0.008;
      impulso = -d * 0.3;
    }],
    [mango, 'pointerup', () => { dedo = null; }],
    [mango, 'pointercancel', () => { dedo = null; }],
    [window, 'pointermove', (e) => { if (e.pointerType === 'mouse') { raton.x = (e.clientX / W) * 2 - 1; raton.y = (e.clientY / H) * 2 - 1; } }],
    [window, 'resize', medir],
    [canvas, 'webglcontextlost', () => quitar()],
  ];

  let quitada = false;
  quitar = () => {
    if (quitada) return;
    quitada = true;
    cancelAnimationFrame(cuadro);
    eventos.forEach(([nodo, tipo, accion]) => nodo.removeEventListener(tipo, accion));
    delete raiz.dataset.objetos;
    canvas.remove();
    escena.traverse((nodo) => {
      nodo.geometry?.dispose();
      if (nodo.material) { nodo.material.map?.dispose(); nodo.material.bumpMap?.dispose(); nodo.material.dispose(); }
    });
    escena.environment.dispose();
    render.dispose();
  };

  if (!vigente()) { quitar(); return null; }
  medir();
  // Se prueba antes de mostrarla, con todo a la vista: si no va fluida ni con menos nitidez, no se pone.
  piezas.forEach(({ cuerpo }, i) => { cuerpo.position.set(i - 2.5, 0, 0); cuerpo.scale.setScalar(0.6); });
  await render.compileAsync(escena, camara);
  if (!vigente()) { quitar(); return null; }
  const gl = render.getContext();
  const demora = () => {
    const pixel = new Uint8Array(4);
    const vuelta = () => { render.render(escena, camara); gl.readPixels(0, 0, 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, pixel); };
    vuelta();
    const inicio = performance.now();
    for (let i = 0; i < 3; i += 1) vuelta();
    return (performance.now() - inicio) / 3;
  };
  if (demora() > CUADRO && nitidez > 1) { nitidez = 1; medir(); }
  if (nitidez === 1 && demora() > CUADRO) { quitar(); return null; }
  eventos.forEach(([nodo, tipo, accion]) => nodo.addEventListener(tipo, accion, { passive: true }));
  raiz.append(canvas);
  colocar(0.016);
  render.render(escena, camara);
  raiz.dataset.objetos = '';
  cuadro = requestAnimationFrame(pintar);
  return quitar;
};
