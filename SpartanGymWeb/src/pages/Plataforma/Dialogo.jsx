import { useId, useRef, useState } from 'react';
import { useFocoDialogo } from '../../utils/useFocoDialogo';

// Sin respuesta, o con una del servidor intermedio, el cambio pudo haberse guardado.
const sinRespuesta = ({ status }) => !status || status >= 500;
const NO_SABEMOS = 'No sabemos si se guardó. Reintenta sin cambiar nada, o cierra y revisa antes de volver a hacerlo.';

const Dialogo = (props) => {
  const { titulo, children, textoEnviar, textoEnviando = 'Guardando…', peligro, deshabilitado, onEnviar, onCerrar, terminado } = props;
  const id = useId();
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');
  const [confirmar, setConfirmar] = useState(false);
  const enviandoRef = useRef(false);
  const revisar = useRef(false);
  const botonRef = useRef(null);
  const cerrar = () => { if (!enviandoRef.current) onCerrar(revisar.current); };
  const dialogoRef = useFocoDialogo(() => { if (!terminado) cerrar(); });

  const enviar = async (evento) => {
    evento.preventDefault();
    if (enviandoRef.current || terminado) return;
    enviandoRef.current = true;
    // Los campos se bloquean al enviar: el foco no puede quedarse en uno.
    botonRef.current?.focus();
    setEnviando(true);
    setError('');
    try {
      await onEnviar(confirmar);
    } catch (errorApi) {
      const preguntar = errorApi.codigo === 'CONFIRMAR_SUSPENSION';
      if (sinRespuesta(errorApi) || (errorApi.status === 409 && !preguntar)) revisar.current = true;
      setConfirmar(preguntar);
      setError(sinRespuesta(errorApi) ? NO_SABEMOS : errorApi.message);
    } finally {
      enviandoRef.current = false;
      setEnviando(false);
    }
  };

  // Lo que se confirmó era con los datos de antes.
  const alCambiar = () => { setError(''); setConfirmar(false); };

  return (
    <div className="pf-velo">
      <form ref={dialogoRef} role="dialog" aria-modal="true" aria-labelledby={id} onSubmit={enviar} onChange={alCambiar} className="pf-dialogo">
        <h2 id={id} className="pf-h2">{titulo}</h2>
        <fieldset disabled={enviando} className="pf-cuerpo">{children}</fieldset>
        {error && <p role="alert" className="pf-error">{error}</p>}
        <footer>
          {terminado
            ? <button key="listo" type="button" autoFocus onClick={cerrar} className="pf-boton pf-boton-principal">Listo</button>
            : (
              <>
                <button type="button" onClick={cerrar} disabled={enviando} className="pf-boton">Cancelar</button>
                {/* aria-disabled mientras se envía: el foco se queda en el botón. */}
                <button ref={botonRef} type="submit" disabled={deshabilitado} aria-disabled={enviando}
                  className={`pf-boton ${peligro || confirmar ? 'pf-boton-peligro' : 'pf-boton-principal'}`}>
                  {enviando ? textoEnviando : confirmar ? 'Sí, suspender ahora' : textoEnviar}
                </button>
              </>
            )}
        </footer>
      </form>
    </div>
  );
};

/**
 * Formulario en un diálogo. Envía una sola vez, queda abierto mientras se envía y enseña el error ahí
 * mismo. Si la API avisa que el cambio suspende al gimnasio, lo pregunta y repite con la confirmación.
 *
 * @param onEnviar  función asíncrona; recibe true si ya se confirmó la suspensión. Quien lo usa lo cierra.
 * @param onCerrar  recibe true si un envío falló y pudo haberse guardado: hay que volver a pedir los datos
 * @param terminado ya no hay nada que enviar: solo queda «Listo», y Escape no lo cierra
 */
export default Dialogo;
