import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ExternalLink } from 'lucide-react';
import TextoFormato from '../../components/TextoFormato';
import { plataformaApi } from '../../services/api';
import { fechaDia, fechaYHora } from '../../utils/fechaLocal';
import { BORRADOR_REEMBOLSO, porLlenar } from './borradorReembolso';
import { Campo, Casilla, Entrada } from './Campos';

const opcional = (texto) => texto.trim() || null;

/** Lo que ve cualquiera en la página principal: contacto, planes y política de reembolso. */
const PaginaPrincipal = () => {
  const [datos, setDatos] = useState(null);
  const [error, setError] = useState(false);
  const pedir = useCallback(() => Promise.all([plataformaApi.producto(), plataformaApi.planes()])
    .then(([ajustes, planes]) => { setDatos({ ajustes, planes }); setError(false); }).catch(() => setError(true)), []);
  useEffect(() => { void pedir(); }, [pedir]);

  return (
    <div className="pf-pila">
      <div className="pf-titular">
        <h1 className="pf-h1">Página principal</h1>
        <a href="/" target="_blank" rel="noreferrer" className="pf-boton"><ExternalLink size={16} aria-hidden="true" /> Ver la página</a>
      </div>
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">No se pudo cargar lo de la página principal.</p>
          <button type="button" onClick={pedir} className="pf-boton">Reintentar</button>
        </div>
      )}
      {!datos && !error && <p role="status" className="pf-suave">Cargando…</p>}
      {datos && (
        <>
          <PlanesVisibles planes={datos.planes} />
          <Formulario ajustes={datos.ajustes} />
        </>
      )}
    </div>
  );
};

const PlanesVisibles = ({ planes }) => {
  const visibles = planes.filter(({ publico, activo }) => publico && activo);
  return (
    <section aria-labelledby="titulo-visibles" className="pf-panel pf-pila-corta">
      <h2 id="titulo-visibles" className="pf-h2">Planes que se ven</h2>
      <p>{visibles.length ? `${visibles.map(({ nombre }) => nombre).join(', ')}.` : 'Ninguno: la sección de planes no aparece.'}</p>
      <p className="pf-nota">Se elige en cada plan, con «Se ve en la página principal». <Link to="/plataforma/planes" className="pf-enlace">Ir a los planes</Link></p>
    </section>
  );
};

const Formulario = ({ ajustes }) => {
  const [guardado, setGuardado] = useState(ajustes);
  const [correo, setCorreo] = useState(ajustes.correo || '');
  const [whatsapp, setWhatsapp] = useState(ajustes.whatsapp || '');
  const [politica, setPolitica] = useState(ajustes.politicaReembolso || '');
  const [publicada, setPublicada] = useState(ajustes.politicaPublicada);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const [aviso, setAviso] = useState('');
  const politicaRef = useRef(null);
  const faltan = porLlenar(politica);

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setError('');
    setAviso('');
    if (publicada && !politica.trim()) return setError('Escribe la política antes de publicarla.');
    if (publicada && faltan.length) return setError(`Para publicar la política falta llenar: ${faltan.join(', ')}.`);
    setGuardando(true);
    try {
      setGuardado(await plataformaApi.guardarProducto({
        correo: opcional(correo), whatsapp: opcional(whatsapp.replace(/\D/g, '')), politicaReembolso: opcional(politica), politicaPublicada: publicada,
      }));
      setAviso('Guardado. En la página principal se ve en un minuto.');
    } catch (errorApi) {
      setError(errorApi.status ? errorApi.message : 'No sabemos si se guardó. Revisa tu conexión y vuelve a guardar.');
    } finally {
      setGuardando(false);
    }
    return undefined;
  };

  return (
    <form onSubmit={guardar} className="pf-pila">
      <section aria-labelledby="titulo-contacto-producto" className="pf-panel pf-pila">
        <h2 id="titulo-contacto-producto" className="pf-h2">Contacto de ventas y soporte</h2>
        <div className="pf-dos">
          <Campo etiqueta="WhatsApp, con código de país"><Entrada type="tel" maxLength={25} pattern="\D*(\d\D*){8,15}" title="De 8 a 15 números, con el código de país." placeholder="505 0000 0000" value={whatsapp} onValor={setWhatsapp} /></Campo>
          <Campo etiqueta="Correo"><Entrada type="email" maxLength={100} value={correo} onValor={setCorreo} /></Campo>
        </div>
        <p className="pf-nota">Con uno basta. Activa «Pedir una demo», los botones de cada plan y el pedido de un plan a la medida. Vacíos, no aparecen.</p>
      </section>

      <section aria-labelledby="titulo-politica" className="pf-panel pf-pila">
        <div className="pf-titular">
          <h2 id="titulo-politica" className="pf-h2">Política de reembolso</h2>
          {!politica.trim() && (
            <button type="button" onClick={() => { setPolitica(BORRADOR_REEMBOLSO); politicaRef.current?.focus(); }} className="pf-boton pf-boton-chico">Empezar con un borrador</button>
          )}
        </div>
        <div className="pf-politica">
          <div className="pf-pila-corta">
            <Campo etiqueta="Texto">
              <textarea ref={politicaRef} rows={18} maxLength={10000} value={politica} onChange={(evento) => setPolitica(evento.target.value)} className="pf-entrada" />
            </Campo>
            <p className="pf-nota">Una línea en blanco separa párrafos. Empieza con «# » para un subtítulo y con «- » para un punto.</p>
          </div>
          <div className="pf-pila-corta">
            <h3 className="pf-nota">Así se verá</h3>
            <div className="pf-vista">{politica.trim() ? <TextoFormato texto={politica} /> : <p className="pf-suave">Todavía no hay texto.</p>}</div>
          </div>
        </div>
        {faltan.length > 0 && <p className="pf-nota">Falta llenar: {faltan.join(', ')}.</p>}
        <Casilla marcada={publicada} onCambio={setPublicada} titulo="Publicarla" detalle="Se abre desde los planes y el pie de la página. Antes de publicarla, conviene que la revise un abogado." />
        {guardado.politicaPublicada && guardado.politicaCambiadaEl && (
          <p className="pf-nota">Publicada, vigente desde el {fechaDia(guardado.politicaCambiadaEl)}. <a href="/reembolsos" target="_blank" rel="noreferrer" className="pf-enlace">Verla</a></p>
        )}
      </section>

      {error && <p role="alert" className="pf-error">{error}</p>}
      {aviso && <p role="status" className="pf-aviso">{aviso}</p>}
      <div className="pf-acciones pf-alinear">
        <button type="submit" aria-disabled={guardando} className="pf-boton pf-boton-principal">{guardando ? 'Guardando…' : 'Guardar'}</button>
        {guardado.actualizadoEn && <p className="pf-nota">Último cambio: {guardado.actualizadoPor}, {fechaYHora(guardado.actualizadoEn)}</p>}
      </div>
    </form>
  );
};

export default PaginaPrincipal;
