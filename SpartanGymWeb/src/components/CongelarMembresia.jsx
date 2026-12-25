import { useRef, useState } from 'react';
import { Play, Snowflake } from 'lucide-react';
import DialogoConfirmar from './DialogoConfirmar';
import { Aviso, Boton, Campo, Dialogo } from './pantalla/Pantalla';
import { sociosApi } from '../services/api';
import { fechaDia, hoyLocal } from '../utils/fechaLocal';

const MAXIMO_DIAS = 180;
const sumarDias = (dia, n) => new Date(Date.parse(dia) + n * 86_400_000).toISOString().slice(0, 10);

/** Pausar la membresía por viaje o lesión: mientras tanto no entra, y los días se le suman al final. */
const CongelarMembresia = ({ ficha, onCambio }) => {
  const [abierto, setAbierto] = useState('');
  const [hasta, setHasta] = useState('');
  const [motivo, setMotivo] = useState('');
  const [errorFecha, setErrorFecha] = useState('');
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);
  const fechaRef = useRef(null);
  const { socio } = ficha;
  const hoy = hoyLocal();

  const congelar = async (evento) => {
    evento.preventDefault();
    if (enviando) return;
    if (!hasta || hasta < hoy || hasta > sumarDias(hoy, MAXIMO_DIAS - 1)) {
      setErrorFecha(`Elige un día entre hoy y el ${fechaDia(sumarDias(hoy, MAXIMO_DIAS - 1))}.`);
      fechaRef.current?.querySelector('input')?.focus();
      return;
    }
    setEnviando(true);
    setError('');
    try {
      onCambio(await sociosApi.congelar(socio.id, { hasta, motivo: motivo.trim() || null }));
      setAbierto('');
    } catch (fallo) {
      setError(fallo.message || 'No se pudo congelar.');
    } finally {
      setEnviando(false);
    }
  };

  if (socio.congeladoHasta) {
    return (
      <div className="pantalla mt-4 grid gap-3">
        <p className="text-sm font-semibold">Congelada hasta el {fechaDia(socio.congeladoHasta)}.</p>
        <Boton icono={Play} onClick={() => setAbierto('reanudar')}>Reanudar</Boton>
        {abierto === 'reanudar' && (
          <DialogoConfirmar
            titulo="¿Reanudar la membresía hoy?"
            mensaje="Podrá entrar desde hoy. El vencimiento se adelanta los días que no usó de la pausa."
            textoConfirmar="Reanudar hoy"
            onConfirmar={async () => { const nueva = await sociosApi.reanudar(socio.id); setAbierto(''); onCambio(nueva); }}
            onCancelar={() => setAbierto('')}
          />
        )}
      </div>
    );
  }
  if (!ficha.membresia) return null;
  return (
    <div className="pantalla mt-4">
      <Boton icono={Snowflake} onClick={() => setAbierto('congelar')}>Congelar</Boton>
      {abierto === 'congelar' && (
        <Dialogo titulo="Congelar la membresía" detalle="Empieza hoy. Mientras dure no puede entrar, y esos días se le suman al vencimiento." onCerrar={() => setAbierto('')}>
          <form noValidate onSubmit={congelar} className="grid gap-4 !border-0 !bg-transparent !shadow-none" ref={fechaRef}>
            <Campo etiqueta="Último día que no viene" type="date" min={hoy} max={sumarDias(hoy, MAXIMO_DIAS - 1)} value={hasta} error={errorFecha} onChange={(e) => { setHasta(e.target.value); setErrorFecha(''); }} />
            <Campo etiqueta="Motivo" opcional maxLength={200} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
            {error && <Aviso tipo="error">{error}</Aviso>}
            <div className="pantalla-dialogo-pie">
              <Boton onClick={() => setAbierto('')}>Cancelar</Boton>
              <Boton principal type="submit" disabled={enviando}>{enviando ? 'Guardando…' : 'Congelar membresía'}</Boton>
            </div>
          </form>
        </Dialogo>
      )}
    </div>
  );
};

export default CongelarMembresia;
