import { useCallback, useState } from 'react';
import { FileText, Printer } from 'lucide-react';
import { usePermisos } from '../context/ModulosContext';
import { fiscalApi } from '../services/api';
import { htmlFacturaFiscal, numeroFiscal } from '../utils/facturaFiscal';
import { useCarga } from '../utils/useCarga';
import { AvisoCarga, ErrorCarga } from './pantalla/Estados';
import { Aviso, Boton, Campo, Dialogo } from './pantalla/Pantalla';

/** Devuelve false si el navegador no dejó abrir la ventana. */
export const imprimirFacturaFiscal = (factura) => {
  const ventana = window.open('', '_blank', 'width=880,height=1000');
  if (!ventana) return false;
  ventana.document.open();
  ventana.document.write(htmlFacturaFiscal(factura));
  ventana.document.close();
  ventana.focus();
  window.setTimeout(() => ventana.print(), 300);
  return true;
};

/** Factura con numeración autorizada de un cobro. Solo se ve si el gimnasio la usa y el puesto lo permite. */
const BotonFacturaFiscal = ({ cobro, de }) => {
  const [abierto, setAbierto] = useState(false);
  const { puede, conFiscal } = usePermisos();
  if (!conFiscal || !puede('FACTURAS')) return null;
  return (
    <>
      <Boton icono={FileText} aria-haspopup="dialog" aria-label={`Factura fiscal de ${de}`} onClick={() => setAbierto(true)}>Factura</Boton>
      {abierto && <DialogoFactura cobro={cobro} onCerrar={() => setAbierto(false)} />}
    </>
  );
};

const DialogoFactura = ({ cobro, onCerrar }) => {
  const clave = JSON.stringify(cobro);
  const [estado, setEstado] = useState(null);
  const [datos, setDatos] = useState({ cliente: '', clienteIdentificacion: '' });
  const [error, setError] = useState('');
  const [emitiendo, setEmitiendo] = useState(false);
  const cargar = useCallback(async () => {
    const actual = await fiscalApi.cobro(JSON.parse(clave));
    setEstado(actual);
    setDatos({ cliente: actual.cliente || '', clienteIdentificacion: actual.clienteIdentificacion || '' });
  }, [clave]);
  const carga = useCarga(cargar);
  const factura = estado?.factura;

  const imprimir = (cual) => {
    if (!imprimirFacturaFiscal(cual)) setError('El navegador no dejó abrir la factura. Permite las ventanas emergentes de esta página.');
  };

  const emitir = async (evento) => {
    evento.preventDefault();
    if (emitiendo) return;
    setEmitiendo(true);
    setError('');
    try {
      const emitida = await fiscalApi.emitir({ ...cobro, cliente: datos.cliente.trim(), clienteIdentificacion: datos.clienteIdentificacion.trim() });
      setEstado({ ...estado, factura: emitida });
    } catch (fallo) {
      setError(fallo.message || 'No se pudo emitir la factura.');
    } finally {
      setEmitiendo(false);
    }
  };

  return (
    <Dialogo titulo={factura ? `Factura ${numeroFiscal(factura)}` : 'Emitir factura'} detalle={factura ? `A nombre de ${factura.cliente}` : undefined} onCerrar={onCerrar}>
      {carga.estado === 'cargando' && <AvisoCarga>Cargando la factura…</AvisoCarga>}
      {carga.estado === 'error' && <ErrorCarga titulo="No se pudo cargar" detalle={carga.detalle} onReintentar={carga.reintentar} />}
      {error && <Aviso tipo="error">{error}</Aviso>}
      {carga.estado === 'listo' && !factura && !estado.sePuede && <Aviso tipo="error">{estado.motivo}</Aviso>}
      {carga.estado === 'listo' && !factura && estado.sePuede ? (
        <form onSubmit={emitir} className="grid gap-4">
          <Campo etiqueta="A nombre de" required maxLength={150} autoComplete="off" data-foco-inicial value={datos.cliente} onChange={(e) => setDatos({ ...datos, cliente: e.target.value })} />
          <Campo etiqueta="RUC o cédula" opcional maxLength={40} autoComplete="off" value={datos.clienteIdentificacion} onChange={(e) => setDatos({ ...datos, clienteIdentificacion: e.target.value })} />
          <p className="pantalla-nota">Usa el siguiente número autorizado. Si te equivocas se anula, pero ese número ya no se puede volver a usar.</p>
          <div className="pantalla-dialogo-pie">
            <Boton onClick={onCerrar}>Cancelar</Boton>
            <Boton type="submit" principal disabled={emitiendo}>{emitiendo ? 'Emitiendo…' : 'Emitir factura'}</Boton>
          </div>
        </form>
      ) : (
        <div className="pantalla-dialogo-pie">
          <Boton onClick={onCerrar}>Cerrar</Boton>
          {factura && <Boton principal icono={Printer} onClick={() => imprimir(factura)}>Imprimir</Boton>}
        </div>
      )}
    </Dialogo>
  );
};

export default BotonFacturaFiscal;
