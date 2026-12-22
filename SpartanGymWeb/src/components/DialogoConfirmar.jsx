import { useId, useRef, useState } from 'react';
import { AlertTriangle } from 'lucide-react';
import { useFocoDialogo } from '../utils/useFocoDialogo';

/**
 * Pregunta antes de una acción (reemplaza a window.confirm y window.prompt). Queda abierto mientras
 * se envía, envía una sola vez y, si la API falla, muestra el error aquí mismo para reintentar.
 *
 * @param onConfirmar función asíncrona; recibe el texto del campo si hay uno. Quien lo usa lo cierra.
 * @param campo       { etiqueta, valorInicial, ayuda, minLength, maxLength } para pedir un texto
 */
const DialogoConfirmar = ({ titulo, mensaje, textoConfirmar, textoCancelar = 'Cancelar', campo, onConfirmar, onCancelar }) => {
  const id = useId();
  const [texto, setTexto] = useState(campo?.valorInicial || '');
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');
  const [campoMalo, setCampoMalo] = useState(false);
  const enviandoRef = useRef(false);
  const campoRef = useRef(null);
  const cancelar = () => { if (!enviandoRef.current) onCancelar(); };
  const dialogoRef = useFocoDialogo(cancelar);

  const confirmar = async (evento) => {
    evento.preventDefault();
    if (enviandoRef.current) return;
    const limpio = texto.trim();
    if (campo && limpio.length < (campo.minLength || 1)) {
      setError(`Escribe al menos ${campo.minLength || 1} letras.`);
      setCampoMalo(true);
      campoRef.current?.focus();
      return;
    }
    enviandoRef.current = true;
    setEnviando(true);
    setError('');
    try {
      await onConfirmar(campo ? limpio : undefined);
    } catch (errorApi) {
      setError(errorApi?.message || 'No se pudo completar. Inténtalo de nuevo.');
    } finally {
      enviandoRef.current = false;
      setEnviando(false);
    }
  };

  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center overflow-y-auto bg-black/70 p-4" onMouseDown={(evento) => { if (evento.target === evento.currentTarget) cancelar(); }}>
      <form
        ref={dialogoRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={`${id}-titulo`}
        aria-describedby={mensaje ? `${id}-mensaje` : undefined}
        noValidate
        onSubmit={confirmar}
        className="dialogo-confirmar w-full max-w-md rounded-2xl border border-white/10 bg-[#0a0a0a] p-6 text-left shadow-2xl"
      >
        <h2 id={`${id}-titulo`} className="flex items-start gap-2 text-lg font-black text-white">
          <AlertTriangle size={20} aria-hidden="true" className="mt-1 shrink-0 text-aviso" /> {titulo}
        </h2>
        {mensaje && <p id={`${id}-mensaje`} className="mt-3 text-sm leading-6 text-gray-300">{mensaje}</p>}

        {campo && (
          <label className="mt-4 block text-xs font-bold text-gray-300">
            {campo.etiqueta}
            <textarea
              ref={campoRef}
              data-foco-inicial
              rows={3}
              required
              maxLength={campo.maxLength}
              value={texto}
              onChange={(evento) => { setTexto(evento.target.value); setError(''); setCampoMalo(false); }}
              aria-invalid={campoMalo}
              aria-describedby={campo.ayuda ? `${id}-ayuda` : undefined}
              className="campo-sistema mt-1.5 w-full rounded-xl border border-white/10 bg-[#050505] px-3 py-2.5 text-sm font-normal text-white outline-none focus:border-red-600"
            />
            {campo.ayuda && <span id={`${id}-ayuda`} className="mt-1 block font-normal text-gray-400">{campo.ayuda}</span>}
          </label>
        )}

        {error && <p role="alert" className="text-error mt-4 text-sm font-semibold">{error}</p>}

        <div className="mt-6 flex flex-wrap gap-3">
          <button type="button" data-foco-inicial={campo ? undefined : true} disabled={enviando} onClick={cancelar} className="min-h-11 flex-1 rounded-xl border border-white/15 px-4 text-sm font-semibold text-gray-300 hover:bg-white/10 disabled:opacity-60">
            {textoCancelar}
          </button>
          {/* aria-disabled y no disabled: el foco se queda en el botón mientras se envía. */}
          <button type="submit" aria-disabled={enviando} className="min-h-11 flex-1 rounded-xl bg-red-600 px-4 text-sm font-bold text-white hover:bg-red-700 aria-disabled:cursor-wait aria-disabled:opacity-70">
            {enviando ? 'Enviando…' : textoConfirmar}
          </button>
        </div>
      </form>
    </div>
  );
};

export default DialogoConfirmar;
