import { useEffect, useRef, useState } from 'react';
import { KeyRound } from 'lucide-react';
import { authApi } from '../services/api';
import { AvisoError, BotonAcceso, CampoTexto } from './acceso/Acceso';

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
  const formulario = useRef(null);
  const enfocarCodigo = () => formulario.current?.querySelector('input')?.focus();

  useEffect(enfocarCodigo, []);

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
      enfocarCodigo();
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
      enfocarCodigo();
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
    <form ref={formulario} onSubmit={confirmar} aria-busy={enviando} noValidate>
      <p>
        Enviamos un código de 6 dígitos a <strong className="wrap-anywhere">{email}</strong>. Vence en 15 minutos.
      </p>
      <CampoTexto
        id="codigo-verificacion"
        className="acceso-codigo"
        etiqueta="Código de verificación"
        icono={KeyRound}
        name="codigo"
        value={codigo}
        onChange={(valor) => {
          setCodigo(valor.replace(/\D/g, '').slice(0, 6));
          setError('');
          setCodigoMalo(false);
        }}
        inputMode="numeric"
        autoComplete="one-time-code"
        required
        error={codigoMalo ? error : ''}
      />
      {/* La lectura en voz alta del error del código: el texto visible ya está junto al campo. */}
      {codigoMalo && <p role="alert" className="sr-only">{error}</p>}
      {error && !codigoMalo && <AvisoError>{error}</AvisoError>}
      {aviso && <p role="status">{aviso}</p>}
      <BotonAcceso ocupado={enviando}>{enviando ? 'Confirmando…' : 'Confirmar y activar cuenta'}</BotonAcceso>
      <div className="acceso-fila">
        <button type="button" className="acceso-enlace" onClick={onCancelar}>Cambiar correo</button>
        <button type="button" className="acceso-enlace" onClick={reenviar} disabled={espera > 0}>
          {espera > 0 ? `Reenviar en ${espera} s` : 'Reenviar código'}
        </button>
      </div>
    </form>
  );
};

export default VerificarCorreo;
