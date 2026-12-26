# Torniquetes y puertas

La pantalla de la entrada muestra el QR del gimnasio. El socio abre la app, toca **QR** y lo escanea. Si puede entrar, la puerta se abre, la pantalla lo saluda y su asistencia queda registrada.

![La pantalla de la entrada: a la izquierda espera con el código QR y los pasos; a la derecha saluda a Ana, que ya puede pasar](capturas/puerta.webp)

El código sirve para una sola persona. Cambia solo cada 45 segundos y también cada vez que alguien entra.

## Qué hace falta

- Una computadora con Python 3.9 o superior e internet, y su pantalla junto a la puerta. Puede ser la de recepción, con un segundo monitor que mire a la entrada.
- Un relé que mande abrir: uno con dirección en la red del gimnasio, o uno USB con su programa.
- El servidor de la API siempre encendido. En el plan gratis de Render se duerme y la puerta tardaría cerca de un minuto. La base de datos tampoco descansa: la puerta pregunta todo el tiempo.

**Seguridad de las personas:** la puerta tiene que poder abrirse desde adentro sin electricidad ni internet. Eso lo resuelve quien instala la cerradura, no este programa.

## Instalar

1. En el panel: **Configuración → Puertas y sistemas → Agregar puerta**. Copia la clave: no se vuelve a mostrar.
2. Copia la carpeta `scripts/puerta` a la computadora de la puerta.
3. Copia `puerta.ejemplo.ini` como `puerta.ini` y complétalo. Que solo lo pueda leer el usuario que corre el programa: en Linux, `chmod 600 puerta.ini`.
4. `python3 puerta.py --probar` comprueba la conexión y la clave. `python3 puerta.py --abrir` manda abrir una vez. En Windows es `python` en vez de `python3`.
5. `python3 puerta.py` se queda trabajando. Haz que arranque con la computadora.
6. Abre `http://localhost:8123` en el navegador de esa pantalla y ponlo a pantalla completa con F11. En Chrome, un acceso directo con `--kiosk http://localhost:8123` lo hace solo.

Cada puerta lleva su propia clave y su propio programa.

**En una tableta:** pon `pantalla = 0.0.0.0:8123` y abre la dirección de la computadora desde la tableta. Usa una red distinta de la que usan los socios, y quita el apagado automático de la pantalla.

## Qué pasa si algo falla

| Caso | Qué hace |
| --- | --- |
| Sin internet o sin respuesta | No abre y quita el código: la pantalla manda a recepción, que abre a mano. Al volver la conexión pone otro. |
| Se corta justo cuando alguien escanea | La app puede decirle que entró, pero la puerta no se abre sola más tarde. Escanea el código nuevo y abre: sigue siendo una sola asistencia. |
| Sin membresía, vencida o congelada | No abre y queda anotado el intento. La pantalla pide pasar por recepción, sin decir por qué. |
| Dos socios escanean el mismo código | Entra el primero. Al otro, la app le pide escanear el nuevo. |
| Socio de otra sucursal | No abre, salvo que la clave se haya creado para todas. |
| Vuelve a entrar el mismo día | Abre. Cuenta como una sola asistencia. |
| Llega sin teléfono, o la app no puede abrir su cámara | Recepción lo registra con su nombre y abre a mano. |
| El relé no responde | Lo dice en la pantalla. La entrada ya quedó registrada: hay que abrir a mano. |
| Se pierde la computadora | Quita la clave en el panel y deja de servir en ese momento, también el código que esté en la pantalla. |

La clave de una puerta solo sirve para mostrar códigos y saber quién escaneó los suyos: no lee otros datos de los socios ni cobros.

## Lo que no evita

- **Una foto del código.** Un socio puede mandarle a otro la foto, y ese otro puede abrir la puerta desde lejos durante menos de un minuto. Queda registrado con su nombre. Un código impreso sería peor: por eso no hay.
- **Entrar dos a la vez.** Con una puerta normal, detrás de uno pueden pasar varios. Eso lo evita un torniquete.

## Sin probar

El programa se probó contra la API con un relé simulado, y el código se leyó desde una captura de la pantalla con la misma biblioteca que usa la app. Falta probarlo con un relé, una puerta y un teléfono de verdad. Sus pruebas: `python3 -m unittest probar_puerta`, dentro de la carpeta.
