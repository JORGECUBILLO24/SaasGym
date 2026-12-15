# Revisión de diseño Android

## Cambios aplicados
- Inicio de sesión: márgenes de sistema y teclado, logo acotado para pantallas pequeñas, contraste de campos mejorado, descripción accesible del control de contraseña y errores persistentes.
- Recuperación: fundido de 150 ms al abrir y 100 ms al cerrar, conservando controles nativos y escala de animación del sistema.
- Navegación entre sesiones: Crossfade de 150 ms; Material/Compose respeta la escala de animación Android.
- Tema: paleta Material oscura consistente con superficies oscuras existentes; colores de contorno y texto secundario definidos, jerarquía tipográfica común.
- Entrenador: etiquetas de navegación a 12sp, indicador de selección visible, contraste de texto secundario mejorado y feedback de estado de 150 ms.
- Socio: iconos de navegación de tamaño estable y etiquetas legibles a 12sp.
- Roles: administración y recepción reciben instrucción de usar el panel web; ya no se envían por defecto a pantallas de socio.
- Base de datos: scrips.txt obsoleto remite ahora al esquema raíz vigente.

## Ejecución y validación
- assembleDebug correcto, APK instalado y actividad iniciada en Pixel_10a (emulator-5554).
- Inspección visual de login mediante captura del emulador: formulario y acción principal visibles, imagen y marca conservadas.
- Pantallas autenticadas revisadas en código. No se validaron visualmente socio/entrenador porque la base local solo tiene la cuenta inicial de administración.
- Persisten avisos preexistentes de APIs de cámara/deprecaciones Compose; no impiden compilar.

## Alcance pendiente
La revisión mejora los fundamentos compartidos y superficies principales. No equivale a una validación de cada flujo con datos reales ni a un rediseño exhaustivo de todos los formularios internos. Se requieren cuentas de socio y entrenador y sus datos para esa comprobación.

## Revisión de diciembre 2026: funciones completas y sin fallos
Probado en el emulador Pixel_10a contra la API local con un socio y un entrenador de prueba
(inicio de sesión, pagos, transferencia, avisos, perfil, crear y editar rutina, ficha del socio).

- Sesión: el socio ya puede cerrar sesión (antes no había botón). Si la API rechaza el token, la
  app vuelve al inicio de sesión con un aviso en lugar de llenar la pantalla de errores.
- Código del gimnasio: se recuerda tras un inicio correcto. Antes, al reabrir la app volvía a
  "spartan-gym" y se mostraba la marca de otro gimnasio.
- Botón atrás: vuelve a la pantalla anterior; el formulario de rutina pide confirmar antes de
  descartar cambios.
- Errores: mensajes para personas en lugar de "Error HTTP 500"; el inicio de sesión muestra el
  motivo real (gimnasio inexistente, demasiados intentos, credenciales).
- Transferencia: un fallo al enviar ya no hace desaparecer el formulario.
- Rutinas del entrenador: editar desde el celular ya no borra la portada, los días ni los datos de
  cardio; series y repeticiones se pueden borrar y reescribir; el formulario dice qué falta para
  guardar y muestra el error de la API a la vista.
- Carga: datos en paralelo; el entrenador ya no recarga todo con pantalla de carga en cada pestaña.
- Fechas legibles también en Android 7 (antes "Sin fecha" por usar java.time con minSdk 24).
- Pagos muestran su estado real y la moneda configurada.
