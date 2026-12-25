# Pesas y objetos 3D de la portada

`escena.js` dibuja la mancuerna, el disco, la pesa rusa, la credencial, el QR en relieve, las monedas, el termo, el frasco y el cronómetro que se ven en la portada (`SpartanGymWeb/src/assets/pesas`). Son modelos propios hechos con código: no usan fotos ni modelos de terceros.

La portada los usa de dos formas:

- **En vivo:** `SpartanGymWeb/src/pages/Producto/escena3d.js` tiene la mancuerna, la credencial, las monedas, el QR, el frasco y el cronómetro, con menos detalle. Se descarga aparte, con three.js, cuando la portada ya se ve.
- **En imagen:** los mismos seis en `src/assets/pesas`, para quien pidió menos movimiento o no tiene un equipo que los dibuje con fluidez. Cada imagen marca también dónde se detiene su modelo.

El disco, la pesa rusa y el termo ya no se usan; quedan aquí por si vuelven.

Para cambiarlas:

1. En una carpeta aparte, instala `three@0.170` y `esbuild`, y empaqueta `escena.js`.
2. Ábrelo en una página que cargue la fuente Archivo. `await pinta(pieza, ancho, alto, [x, y, z], distancia)` devuelve un PNG con fondo transparente.
3. Vistas usadas:
   - `disco`: `1100, 1100, [.3, .7, .12], 10.4`
   - `rusa`: `900, 1100, [.12, -.4, -.14], 9.8`
   - `mancuerna`: `1440, 1040, [.4, -.62, .24], 9.6`
   - `credencial`: `1200, 1000, [.28, -.5, .14], 11`
   - `qr`: `1100, 1100, [-.3, .55, .1], 12` (el dibujo es inventado: no lleva a ningún lado)
   - `monedas`: `1000, 1100, [.5, .3, -.08], 10.5`
   - `termo`: `900, 1200, [.22, -.1, .2], 12.5`
   - `tarro`: `1000, 1100, [.28, .12, -.12], 11`
   - `cronometro`: `1000, 1100, [.1, -.5, -.14], 11.5`
