import { useEffect, useRef, useState } from 'react';
import { AlertCircle, MailCheck, RotateCw } from 'lucide-react';
import { authApi } from '../services/api';

const SEGUNDOS_PARA_REENVIAR = 60;

/**
 * Paso para confirmar el correo de una cuenta nueva: la persona escribe el código de 6 dígitos
 * que le enviamos. Al confirmarlo la API abre la sesión y se llama a `onVerificado(sesion)`.
 */
const VerificarCorreo = ({ email, gimnasioSlug, onVerificado, onCancelar }) => {
  const [codigo, setCodigo] = useState('');
  const [error, setError] = useState('');
  // Solo cuando lo que falló es el código: sin conexión o al reenviar, el campo no tiene la culpa.
  const [codigoMalo, setCodigoMalo] = useState(false);
  const [aviso, setAviso] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [espera, setEspera] = useState(SEGUNDOS_PARA_REENVIAR);
  const campo = useRef(null);

  useEffect(() => {
    campo.current?.focus();
  }, []);

  useEffect(() => {
    if (espera <= 0) return undefined;
    const temporizador = window.setTimeout(() => setEspera((s) => s - 1), 1000);
    return () => window.clearTimeout(temporizador);
  }, [espera]);

  const confirmar = async (e) => {
    e.preventDefault();
    if (codigo.length !== 6) {
      setError('Escribe los 6 dígitos del código.');
      setCodigoMalo(true);
      return;
    }
    setError('');
    setCodigoMalo(false);
    setAviso('');
    setEnviando(true);
    try {
      const sesion = await authApi.verificarCorreo(email, codigo, gimnasioSlug);
      onVerificado(sesion);
    } catch (err) {
      setError(err.status ? err.message : 'No se pudo conectar con la API. Verifica tu conexión a internet.');
      setCodigoMalo(err.status === 400);
      setCodigo('');
      campo.current?.focus();
    } finally {
      setEnviando(false);
    }
  };

  const reenviar = async () => {
    setError('');
    setCodigoMalo(false);
    setAviso('');
    setEspera(SEGUNDOS_PARA_REENVIAR);
    try {
      await authApi.reenviarCodigo(email, gimnasioSlug);
      setAviso('Te enviamos un código nuevo. El anterior ya no sirve.');
    } catch (err) {
      setError(err.message || 'No se pudo reenviar el código.');
    }
  };

  return (
    <form onSubmit={confirmar} className="space-y-4" aria-busy={enviando}>
      <div className="flex flex-col items-center text-center gap-2">
        <span className="flex h-12 w-12 items-center justify-center rounded-full border border-white/15 bg-white/[0.06]">
          <MailCheck className="h-6 w-6 text-white" />
        </span>
        <h2 className="text-lg font-black uppercase tracking-tight text-white">Confirma tu correo</h2>
        <p className="text-xs sm:text-sm text-neutral-400 leading-relaxed">
          Enviamos un código de 6 dígitos a <strong className="text-white break-all">{email}</strong>.
          Escríbelo aquí para activar tu cuenta. Vence en 15 minutos.
        </p>
      </div>

      <div>
        <label htmlFor="codigo-verificacion" className="block text-xs font-bold uppercase tracking-wider text-neutral-400 mb-1.5">
          Código de verificación
        </label>
        <input
          ref={campo}
          id="codigo-verificacion"
          name="codigo"
          value={codigo}
          onChange={(e) => {
            setCodigo(e.target.value.replace(/\D/g, '').slice(0, 6));
            setError('');
            setCodigoMalo(false);
          }}
          inputMode="numeric"
          autoComplete="one-time-code"
          pattern="\d{6}"
          maxLength={6}
          required
          placeholder="••••••"
          aria-invalid={codigoMalo}
          aria-describedby={error ? 'codigo-error' : undefined}
          className="w-full rounded-2xl border border-white/10 bg-[#121111] py-3 text-center font-mono text-2xl tracking-[0.6em] text-white placeholder-neutral-700 outline-none transition-all focus:border-white/30 focus:bg-[#181616] focus:ring-1 focus:ring-white/20"
        />
      </div>

      {error && (
        <div id="codigo-error" role="alert" className="flex items-start gap-2.5 rounded-2xl border border-white/15 bg-white/[0.05] p-3 text-xs text-neutral-200">
          <AlertCircle className="h-4 w-4 shrink-0 text-white mt-0.5" />
          <span>{error}</span>
        </div>
      )}
      {aviso && (
        <p role="status" className="rounded-2xl border border-white/10 bg-white/[0.04] p-3 text-xs text-neutral-300">
          {aviso}
        </p>
      )}

      <button
        type="submit"
        disabled={enviando || codigo.length !== 6}
        className="w-full h-11 rounded-2xl bg-white text-black font-bold text-xs sm:text-sm tracking-wide uppercase transition-all hover:bg-neutral-200 active:scale-[0.98] disabled:opacity-50 disabled:cursor-not-allowed flex items-center justify-center gap-2 cursor-pointer"
      >
        {enviando ? (
          <>
            <span className="h-4 w-4 border-2 border-black/30 border-t-black rounded-full animate-spin" />
            <span>Confirmando…</span>
          </>
        ) : 'Confirmar y activar cuenta'}
      </button>

      <div className="flex items-center justify-between text-xs">
        <button type="button" onClick={onCancelar} className="text-neutral-400 hover:text-white transition-colors">
          ← Cambiar correo
        </button>
        <button
          type="button"
          onClick={reenviar}
          disabled={espera > 0}
          className="inline-flex items-center gap-1.5 font-semibold text-white disabled:text-neutral-500 disabled:cursor-not-allowed hover:underline disabled:no-underline"
        >
          <RotateCw className="h-3.5 w-3.5" />
          {espera > 0 ? `Reenviar en ${espera} s` : 'Reenviar código'}
        </button>
      </div>
    </form>
  );
};

export default VerificarCorreo;
