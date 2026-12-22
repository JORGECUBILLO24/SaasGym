import { useId, useRef, useState } from 'react';
import { useFocoDialogo } from '../../utils/useFocoDialogo';

const Dialogo = (props) => {
  const { titulo, children, textoEnviar, textoEnviando = 'Guardando…', peligro, deshabilitado, onEnviar, onCerrar, terminado } = props;
  const id = useId();
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');
  const [confirmar, setConfirmar] = useState(false);
  const enviandoRef = useRef(false);
  const cerrar = () => { if (!enviandoRef.current) onCerrar(); };
  const dialogoRef = useFocoDialogo(() => { if (!terminado) cerrar(); });

  const enviar = async (evento) => {
    evento.preventDefault();
    if (enviandoRef.current || terminado) return;
    enviandoRef.current = true;
    setEnviando(true);
    setError('');
    try {
      await onEnviar(confirmar);
    } catch (errorApi) {
      setConfirmar(errorApi.codigo === 'CONFIRMAR_SUSPENSION');
      setError(errorApi.message || 'No se pudo completar. Inténtalo de nuevo.');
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
        {children}
        {error && <p role="alert" className="pf-error">{error}</p>}
        <footer>
          {terminado
            ? <button key="listo" type="button" autoFocus onClick={cerrar} className="pf-boton pf-boton-principal">Listo</button>
            : (
              <>
                <button type="button" onClick={cerrar} disabled={enviando} className="pf-boton">Cancelar</button>
                {/* aria-disabled mientras se envía: el foco se queda en el botón. */}
                <button type="submit" disabled={deshabilitado} aria-disabled={enviando}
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
 * @param terminado ya no hay nada que enviar: solo queda «Listo», y Escape no lo cierra
 */
export default Dialogo;
