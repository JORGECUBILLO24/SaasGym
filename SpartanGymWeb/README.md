# Web de SaasGym

Portada del producto, página pública de cada gimnasio, panel del dueño y de recepción, y panel de la plataforma. Hecha con React 19 y Vite.

## Desarrollo

Con la API corriendo en `http://localhost:8080` (ver el [README principal](../README.md#correrlo-en-local)):

```bash
npm ci
npm run dev
```

Queda en <http://localhost:5173>. No necesita `.env`: Vite reenvía `/api` a la API. Si quieres cambiar algo, copia `.env.example` como `.env`; las variables están explicadas en [Configuración](../README.md#configuración).

Lo que empieza con `VITE_` queda a la vista en el navegador: ahí no va ninguna clave.

## Dónde está cada cosa

| Carpeta | Qué hay |
| --- | --- |
| `src/pages/Producto` | Portada de SaasGym y páginas legales |
| `src/pages/Gimnasio` | Página pública de cada gimnasio |
| `src/pages/Admin` y `src/pages/Recepcionista` | Panel del dueño y de recepción |
| `src/pages/Plataforma` | Panel de quien administra los gimnasios |
| `src/pages/PantallaAsistencia` | Pantalla con el código QR de la entrada |
| `src/services/api.ts` | Llamadas a la API y sesión |

## Antes de subir un cambio

```bash
npm run lint
npm run typecheck
npm test
npm run build
```
