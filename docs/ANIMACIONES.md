# Animaciones de los ejercicios

## Origen y licencia

| | |
|---|---|
| Fuente | https://github.com/AbanoubAmir/open-exercise-figures |
| Commit | `e70493854afa3a8ceb6d049e975b81f0c9d08f8c` |
| Licencia | CC0 1.0 (dominio público). Copia junto a las imágenes: `SpartanGymAPI/src/main/resources/static/animaciones/LICENSE-CC0.txt` |
| Archivos | 496 animaciones y 496 imágenes fijas, una por ejercicio |

Reemplazan a los 540 GIF anteriores, que no tenían licencia conocida.

## Qué se cambió

De 480 a 400 px, uno de cada dos cuadros con el doble de duración (mismo ritmo) y WebP con calidad 70. En total 22 MB; los GIF pesaban 52 MB.

- `/animaciones/<codigo>.webp`: animada. La usan la web y la app.
- `/animaciones/fijas/<codigo>.webp`: primer cuadro. La usa la app en las listas y en Android menor a 9, que no anima WebP.

La ruta es nueva para que nadie siga viendo los GIF guardados. La migración `V30` cambia `ejercicios.gif_url`.

## Cómo se comprobaron

Los 536 códigos existen en la fuente y 506 nombres coinciden exactos. Aun así se compararon los 536 a ojo, en inicio y final, contra el nombre y las instrucciones. 40 no corresponden o dejan duda y quedan **sin animación** (se ve un icono):

| Código | Ejercicio | Motivo |
|---|---|---|
| 0040 | Elevación frontal y pullover con barra | El dibujo muestra otro ejercicio u otro equipo |
| 0051 | Sentadilla Jefferson con barra | El dibujo muestra otro ejercicio u otro equipo |
| 0059 | Curl predicador acostado con barra | El dibujo muestra otro ejercicio u otro equipo |
| 0066 | Peso muerto lateral con barra a una mano | El dibujo muestra otro ejercicio u otro equipo |
| 0098 | Sentadilla lateral con barra | El dibujo muestra otro ejercicio u otro equipo |
| 0149 | Extensión alternada de tríceps en polea | El dibujo muestra otro ejercicio u otro equipo |
| 0231 | Extensión de tríceps a un brazo de pie en polea | El dibujo muestra otro ejercicio u otro equipo |
| 0240 | Aperturas inversas boca arriba en polea | El dibujo muestra otro ejercicio u otro equipo |
| 0309 | Elevación frontal con mancuernas (versión 2) | El dibujo muestra otro ejercicio u otro equipo |
| 0323 | Elevación lateral a un brazo con mancuerna en banco inclinado | El dibujo muestra otro ejercicio u otro equipo |
| 0371 | Sentadilla con salto y mancuernas | El dibujo muestra otro ejercicio u otro equipo |
| 0458 | Aperturas en el suelo (con barra) | El dibujo muestra otro ejercicio u otro equipo |
| 0492 | Flexión inclinada con salto en profundidad | El dibujo muestra otro ejercicio u otro equipo |
| 0496 | Curl inverso de piernas (con apoyo en banco) | El dibujo muestra otro ejercicio u otro equipo |
| 0691 | Abdominal (crunch) lateral sentado (en pared) | El dibujo muestra otro ejercicio u otro equipo |
| 0696 | Curl inverso de piernas autoasistido (en el piso) | El dibujo muestra otro ejercicio u otro equipo |
| 0697 | Curl inverso de piernas autoasistido | El dibujo muestra otro ejercicio u otro equipo |
| 0755 | Sentadilla hack en máquina Smith | El dibujo muestra otro ejercicio u otro equipo |
| 0763 | Elevación inversa de pantorrillas en máquina Smith | El dibujo muestra otro ejercicio u otro equipo |
| 0815 | Fondos de tríceps en el piso | El dibujo muestra otro ejercicio u otro equipo |
| 0816 | Press de tríceps | El dibujo muestra otro ejercicio u otro equipo |
| 1275 | Flexión con caída de rodillas | El dibujo muestra otro ejercicio u otro equipo |
| 1772 | Elevación de codos - flexión inversa | El dibujo muestra otro ejercicio u otro equipo |
| 2400 | Curl femoral inverso (en máquina de dominadas con polea) | El dibujo muestra otro ejercicio u otro equipo |
| 2804 | Sentadilla con mancuernas con apoyo (variante 2) | El dibujo muestra otro ejercicio u otro equipo |
| 3019 | Dominadas en banco | El dibujo muestra otro ejercicio u otro equipo |
| 0221 | Abdominal (crunch) con inclinación lateral en polea (sobre BOSU) | Falta el apoyo o el agarre que lo define |
| 0359 | Aperturas inversas a un brazo con mancuerna (con apoyo) | Falta el apoyo o el agarre que lo define |
| 2803 | Sentadilla con mancuernas con apoyo | Falta el apoyo o el agarre que lo define |
| 3012 | Fondos escapulares | Falta el apoyo o el agarre que lo define |
| 3167 | Remo en sentadilla con peso corporal (con toalla) | Falta el apoyo o el agarre que lo define |
| 3168 | Remo en sentadilla con peso corporal | Falta el apoyo o el agarre que lo define |
| 0170 | Aperturas inclinadas en polea (sobre pelota de estabilidad) | El nombre y las instrucciones no describen lo mismo |
| 0365 | Curl de muñeca neutro con mancuernas sobre banco | El nombre y las instrucciones no describen lo mismo |
| 0366 | Curl de muñeca neutro a un brazo con mancuerna sobre banco | El nombre y las instrucciones no describen lo mismo |
| 0397 | Curl de muñeca neutro con mancuernas sentado | El nombre y las instrucciones no describen lo mismo |
| 0727 | Elevación de pantorrilla a una pierna (sobre una mancuerna) | El nombre y las instrucciones no describen lo mismo |
| 0769 | Zancada de velocista en máquina Smith | Postura dudosa o insegura |
| 1264 | Aperturas inclinadas a un brazo en polea sobre pelota de ejercicios | Postura dudosa o insegura |
| 1370 | Elevación de talones sobre barra en el suelo | Postura dudosa o insegura |

## Pendiente de confirmar

**El origen de los textos de `ejercicios.json` no está anotado en el repositorio.** Entraron en el commit `a97b482a` (16 de noviembre de 2026) junto con los GIF, traducidos del inglés, y no se dice de dónde. Los códigos y nombres en inglés son los mismos que usan otros catálogos públicos de ejercicios, pero eso no aclara su licencia. Las instrucciones de la fuente nueva sí son CC0 y podrían reemplazarlos.

En algunos ejercicios el nombre y las instrucciones no coinciden (los marcados arriba); convendría que un entrenador los revise.
