# La app con la marca de un gimnasio

La app general ya toma el logo y los colores del gimnasio al escribir su código. Esto es otra cosa: una app aparte en la tienda, con el nombre y el ícono del gimnasio, que no pregunta el código.

## Crear la de un gimnasio

1. Copia `SpartanGymApp/marcas/ejemplo` a una carpeta **fuera del repositorio**, que es público.
2. Completa `marca.properties`:
   - `id`: identifica la app en la tienda. No puede repetirse ni cambiar después de publicarla.
   - `nombre`: el que se ve bajo el ícono, de 2 a 30 letras.
   - `codigo`: el código con que ese gimnasio entra a SaasGym.
   - `color`: el que se ve hasta que llega la marca de la API.
3. En `res/` van los archivos propios, con el mismo nombre que en `app/src/main/res`:
   - `drawable/ic_launcher_background.xml` y `drawable/ic_launcher_foreground.xml`: el ícono.
   - `mipmap-*/ic_launcher.png` e `ic_launcher_round.png`: el ícono en Android 7. Si faltan, ahí sale el de SaasGym.
   - `drawable-nodpi/logo_marca_sistema`: el logo del acceso mientras carga el del gimnasio.
4. Compila:

```bash
cd SpartanGymApp
./gradlew assembleRelease -PSAASGYM_MARCA=/ruta/de/la/carpeta
```

Si falta un dato o no vale, la compilación se detiene y dice cuál.

## Publicarla

- Firma cada app con su propia llave y guarda una copia: sin ella no se puede actualizar.
- Google Play revisa las apps casi iguales publicadas desde una misma cuenta. Conviene que cada gimnasio la publique desde la suya.
- Para entrar con Google hay que registrar el `id` y la huella de la llave en Google Cloud.
- Cada versión nueva se compila y se publica una vez por marca.

Solo hay app para Android.
