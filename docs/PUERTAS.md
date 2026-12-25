# Torniquetes y puertas

El socio abre **Entrada → Mostrar mi código para la puerta** en la app y acerca el teléfono al lector. La puerta abre si su membresía vale, y la entrada queda registrada. El código sirve una sola vez, vence a los 3 minutos y se renueva solo.

## Qué hace falta

- Un lector de códigos QR de 2D que lea pantallas, por USB.
- Un relé que mande abrir: uno con dirección en la red del gimnasio, o uno USB con su programa.
- Una computadora pequeña junto a la puerta, con Python 3.9 o superior e internet.
- El servidor de la API siempre encendido. En el plan gratis de Render se duerme y la puerta tardaría cerca de un minuto.

**Seguridad de las personas:** la puerta tiene que poder abrirse desde adentro sin electricidad ni internet. Eso lo resuelve quien instala la cerradura, no este programa.

## Instalar

1. En el panel: **Configuración → Puertas y sistemas → Agregar puerta**. Copia la clave: no se vuelve a mostrar.
2. Copia la carpeta `scripts/puerta` a la computadora de la puerta.
3. Copia `puerta.ejemplo.ini` como `puerta.ini` y complétalo. Que solo lo pueda leer el usuario que corre el programa: `chmod 600 puerta.ini`.
4. `python3 puerta.py --probar` comprueba la conexión y la clave. `python3 puerta.py --abrir` manda abrir una vez.
5. `python3 puerta.py` se queda trabajando. Haz que arranque con la computadora.

### El lector

- **Como teclado** (`lector = teclado`): es lo más común. El programa tiene que estar en primer plano, y el lector configurado para terminar con Enter y con el mismo idioma de teclado que la computadora. Si no coincide, el símbolo `|` llega cambiado y todos los códigos salen como inválidos.
- **Como puerto serie** (`lector = /dev/ttyACM0`, en Linux): funciona sin pantalla y no depende del idioma. Es lo recomendado si el lector lo permite.

## Qué pasa si algo falla

| Caso | Qué hace |
| --- | --- |
| Sin internet o sin respuesta | No abre. Recepción abre a mano. |
| Membresía vencida o congelada | No abre y queda anotado el intento. |
| Código ya usado o vencido | No abre. El socio genera otro. |
| Socio de otra sucursal | No abre, salvo que la clave se haya creado para todas. |
| Vuelve a entrar el mismo día | Abre. Cuenta como una sola asistencia. |
| El relé no responde | Lo dice en pantalla. El código ya se gastó: hay que abrir a mano. |
| Se pierde la computadora | Quita la clave en el panel y deja de servir en ese momento. |

La clave de una puerta solo sirve para preguntar por códigos: no lee socios ni cobros.

## Sin probar

El programa se probó contra la API con un relé simulado (`python3 -m unittest probar_puerta`, dentro de la carpeta). Falta probarlo con un lector, un relé y un teléfono de verdad.
