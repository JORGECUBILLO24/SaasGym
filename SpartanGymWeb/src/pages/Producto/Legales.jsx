import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';
import { useProducto } from '../../utils/useProducto';
import Marco from './Marco';

/*
 * Borradores: describen lo que el sistema hace hoy, según el código. Lo que falta decidir (quién
 * responde por los datos, plazos, precios, ley aplicable) no se escribe aquí: está en el PR.
 */

const Legal = ({ titulo, children }) => (
  <Marco producto={useProducto()}>
    <article className="pg-ancho pg-legal">
      <h1>{titulo}</h1>
      <p className="pg-borrador"><strong>Borrador.</strong> Describe cómo funciona el sistema hoy. Todavía no es el texto definitivo.</p>
      {children}
    </article>
  </Marco>
);

const Tabla = ({ filas }) => (
  <dl>{filas.map(([nombre, detalle]) => <div key={nombre}><dt>{nombre}</dt><dd>{detalle}</dd></div>)}</dl>
);

export const Privacidad = () => (
  <Legal titulo="Privacidad">
    <h2>De quién son los datos</h2>
    <p>
      Cada gimnasio registra a sus socios y a su personal en {NOMBRE_PRODUCTO}. Los datos de un gimnasio
      están separados de los de los demás: su personal solo ve los de su gimnasio, según su rol.
    </p>
    <h2>Qué datos se guardan</h2>
    <Tabla filas={[
      ['Cuenta', 'Nombre, correo, rol, foto si la subes y la contraseña, guardada de forma que nadie puede leerla.'],
      ['Socio', 'Teléfono, cédula y dirección si el gimnasio los registra, sucursal y entrenador asignado.'],
      ['Membresía y pagos', 'Plan, fechas, montos, método de pago, número de factura y, en las transferencias, la referencia y el comprobante. No se guardan números de tarjeta.'],
      ['Asistencia', 'Día y hora de cada entrada y si se permitió.'],
      ['Entrenamiento', 'Rutinas asignadas, series hechas, peso corporal y notas de medidas.'],
      ['Objetivo y comidas', 'Si usas esas partes de la app: edad, sexo, estatura, peso, medidas, objetivo y las comidas que registras.'],
      ['Mensajes', 'Los que se escriben el socio y su entrenador, y los avisos del gimnasio.'],
      ['Compras', 'Productos comprados o apartados en la tienda del gimnasio.'],
    ]} />
    <h2>Para qué se usan</h2>
    <p>
      Para dar acceso, cobrar y renovar membresías, registrar la asistencia, asignar rutinas, vender
      productos, mostrar reportes al gimnasio y enviar correos sobre la cuenta. El sistema no tiene
      publicidad ni herramientas de análisis de visitas.
    </p>
    <h2>Servicios que intervienen</h2>
    <Tabla filas={[
      ['Vercel', 'Publica este sitio y reenvía las consultas al servidor.'],
      ['Render', 'Ejecuta el servidor, en Estados Unidos.'],
      ['Neon', 'Guarda la base de datos.'],
      ['Proveedor de correo', 'Brevo o Resend, según la configuración. Envía los correos: códigos, enlaces para la contraseña y avisos.'],
      ['Google', 'Solo si entras con tu cuenta de Google. Recibimos tu nombre y tu correo.'],
      ['Proveedor de inteligencia artificial', 'Solo si el gimnasio la activó y usas el análisis de comidas o de tu objetivo: recibe la foto o los datos que envías para analizarlos. La foto no se guarda en el sistema.'],
    ]} />
    <h2>Corregir tus datos</h2>
    <p>
      Pide a tu gimnasio que corrija tus datos. Cada cambio que hace el personal en la ficha de un socio
      queda anotado con su fecha.
    </p>
  </Legal>
);

export const Terminos = () => (
  <Legal titulo="Términos y condiciones">
    <h2>Qué es {NOMBRE_PRODUCTO}</h2>
    <p>
      Un sistema web y una app para Android con los que un gimnasio lleva sus socios, membresías,
      entradas, ventas, inventario y rutinas.
    </p>
    <h2>Cuentas</h2>
    <ul>
      <li>Cada cuenta pertenece a un gimnasio y tiene un rol: administrador, recepcionista, entrenador o socio.</li>
      <li>El administrador crea las cuentas de su equipo, cambia sus roles y puede desactivarlas.</li>
      <li>La contraseña es personal. Tras varios intentos fallidos hay que esperar antes de volver a probar.</li>
    </ul>
    <h2>Membresías, pagos y productos</h2>
    <ul>
      <li>Los planes, los precios y las reglas de cada gimnasio los pone ese gimnasio.</li>
      <li>{NOMBRE_PRODUCTO} registra los pagos, pero no cobra ni guarda el dinero.</li>
      <li>Una transferencia no activa la membresía hasta que el gimnasio la aprueba.</li>
      <li>Un pedido hecho en la app se paga y se retira en recepción, y se cancela solo si no se retira a tiempo.</li>
    </ul>
    <h2>Entrada con QR</h2>
    <p>
      El código cambia cada poco y sirve para registrar la entrada en ese momento. El sistema niega el
      paso si la membresía venció o el acceso está suspendido; la decisión final es del gimnasio.
    </p>
    <h2>Análisis con inteligencia artificial</h2>
    <p>
      Las estimaciones de comidas y de objetivos son aproximadas. No reemplazan a un médico ni a un
      nutricionista.
    </p>
  </Legal>
);

export const Cookies = () => (
  <Legal titulo="Cookies">
    <p>
      Usamos una sola cookie propia, necesaria para mantener tu sesión. No hay cookies de publicidad ni
      de análisis de visitas.
    </p>
    <h2>Cookie de sesión</h2>
    <Tabla filas={[
      ['saasgym_sesion', 'Se crea al iniciar sesión y te mantiene dentro. Dura un día o hasta que cierras sesión. El código de la página no puede leerla.'],
    ]} />
    <h2>Lo que se guarda en tu navegador</h2>
    <p>No son cookies: se quedan en tu navegador para que el sitio abra como lo dejaste.</p>
    <Tabla filas={[
      ['saasGym.settings', 'Nombre, logo, colores y moneda de tu gimnasio, y el tema claro u oscuro.'],
      ['saasgym_gym_slug', 'El código del último gimnasio en el que entraste.'],
      ['saasgym_user', 'Tu identificador, tu correo y tu rol, mientras la sesión está abierta.'],
      ['saasGym.currentAccount', 'Los datos visibles de tu cuenta, para mostrarlos en el panel.'],
      ['saasGym.lastLogout', 'Cuándo se cerró la última sesión.'],
      ['global_sucursal_id', 'La sucursal que el administrador eligió ver.'],
    ]} />
    <h2>Google</h2>
    <p>
      Si la entrada con Google está activa, la página de inicio de sesión carga un botón de Google, que
      puede usar sus propias cookies.
    </p>
    <h2>Cómo borrarlas</h2>
    <p>
      Al cerrar sesión se borra la cookie. El resto se borra desde los ajustes de tu navegador, en los
      datos de este sitio.
    </p>
  </Legal>
);
