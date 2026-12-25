import { useCallback, useState } from 'react';
import { FileText, Printer } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import { imprimirFacturaFiscal } from '../../../components/FacturaFiscal';
import { AvisoCarga, ErrorCarga, Lista } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Campo, Dialogo, Encabezado, enfocarPrimerError, Estado, Pantalla, Seccion, Tabla } from '../../../components/pantalla/Pantalla';
import { fiscalApi } from '../../../services/api';
import { fechaYHora, hoyLocal } from '../../../utils/fechaLocal';
import { formatearMoneda } from '../../../utils/configuracionApp';
import { numeroFiscal } from '../../../utils/facturaFiscal';
import { useALaVista } from '../../../utils/useALaVista';
import { useCarga } from '../../../utils/useCarga';

const VACIOS = { razonSocial: '', identificacion: '', direccion: '', telefono: '', nombreImpuesto: 'IVA', leyenda: '', contador: '' };
const paraFormulario = (datos) => Object.fromEntries(Object.keys(VACIOS).map((campo) => [campo, datos?.[campo] ?? VACIOS[campo]]));

/** Facturas con numeración autorizada: quién factura, los números de cada sucursal y las emitidas. */
const Facturacion = () => {
  const [facturacion, setFacturacion] = useState(null);
  const [mensaje, setMensaje] = useState(null);
  const [serie, setSerie] = useState(null);
  const refAviso = useALaVista(mensaje);
  const cargar = useCallback(async () => setFacturacion(await fiscalApi.datos()), []);
  const carga = useCarga(cargar);
  const activa = Boolean(facturacion?.datos?.revisadoEn);

  return (
    <Pantalla>
      <Encabezado titulo="Facturación" detalle="Facturas con la numeración que te autorizaron. Los recibos de siempre siguen saliendo igual." />
      {mensaje && <div ref={refAviso} className="scroll-mt-20"><Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso></div>}
      {carga.estado === 'cargando' && <AvisoCarga>Cargando la facturación…</AvisoCarga>}
      {carga.estado === 'error' && <ErrorCarga titulo="No se pudo cargar la facturación" detalle={carga.detalle} onReintentar={carga.reintentar} />}
      {carga.estado === 'listo' && facturacion && (
        <>
          <p className="pantalla-panel">
            {activa
              ? <><strong>Activa.</strong> {facturacion.datos.contador} revisó los datos. Confirmado el {fechaYHora(facturacion.datos.revisadoEn)} por {facturacion.datos.revisadoPor}.</>
              : <><strong>Apagada.</strong> SaasGym no sabe qué exige la ley a tu gimnasio: pídele a tu contador que revise estos datos, el formato y el impuesto antes de activarla.</>}
          </p>
          <DatosFiscales
            key={facturacion.datos?.revisadoEn || 'sin-revisar'}
            inicial={facturacion.datos}
            tasa={facturacion.tasa}
            onGuardado={(nueva) => {
              setFacturacion(nueva);
              setMensaje({ tipo: 'exito', texto: nueva.datos.revisadoEn ? 'Datos guardados. Ya puedes facturar.' : 'Datos guardados. Falta la revisión del contador para poder facturar.' });
            }}
          />
          <section className="pantalla-panel" aria-labelledby="facturacion-series">
            <h3 id="facturacion-series">Numeración por sucursal</h3>
            <Tabla
              etiqueta="Numeración por sucursal"
              claveDe={(fila) => fila.sucursalId}
              filas={facturacion.series}
              columnas={[
                { id: 'sucursal', titulo: 'Sucursal', principal: true, celda: (f) => <><strong>{f.sucursal}</strong>{f.aviso && <small>{f.aviso}</small>}</> },
                { id: 'autorizacion', titulo: 'Autorización', celda: (f) => f.autorizacion || '—' },
                { id: 'rango', titulo: 'Rango', celda: (f) => (f.hasta ? `${f.serie ? `${f.serie} ` : ''}${f.desde} a ${f.hasta}` : '—') },
                { id: 'siguiente', titulo: 'Siguiente', celda: (f) => (f.quedan > 0 ? f.siguiente : '—') },
                { id: 'accion', titulo: 'Acción', celda: (f) => <Boton aria-label={`Cambiar la numeración de ${f.sucursal}`} onClick={() => { setMensaje(null); setSerie(f); }}>{f.hasta ? 'Cambiar' : 'Poner'}</Boton> },
              ]}
            />
          </section>
          <Emitidas onAnulada={(texto) => setMensaje({ tipo: 'exito', texto })} />
        </>
      )}
      {serie && (
        <DialogoSerie
          serie={serie}
          onCerrar={() => setSerie(null)}
          onGuardada={(nueva) => { setFacturacion(nueva); setSerie(null); setMensaje({ tipo: 'exito', texto: `Numeración de ${serie.sucursal} guardada.` }); }}
        />
      )}
    </Pantalla>
  );
};

const DatosFiscales = ({ inicial, tasa, onGuardado }) => {
  const [datos, setDatos] = useState(() => paraFormulario(inicial));
  const [revisado, setRevisado] = useState(false);
  const [errores, setErrores] = useState({});
  const [error, setError] = useState('');
  const [guardando, setGuardando] = useState(false);
  const campo = (name) => ({
    value: datos[name], error: errores[name], autoComplete: 'off',
    onChange: (e) => { setDatos({ ...datos, [name]: e.target.value }); setErrores({ ...errores, [name]: undefined }); },
  });

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    const nuevos = {};
    for (const [name, texto] of [['razonSocial', 'Escribe la razón social.'], ['identificacion', 'Escribe el RUC o la cédula.'], ['direccion', 'Escribe la dirección.'], ['nombreImpuesto', 'Escribe el nombre del impuesto.']]) {
      if (!datos[name].trim()) nuevos[name] = texto;
    }
    if (revisado && !datos.contador.trim()) nuevos.contador = 'Escribe quién los revisó.';
    setErrores(nuevos);
    if (Object.keys(nuevos).length) {
      enfocarPrimerError(evento.currentTarget);
      return;
    }
    setGuardando(true);
    setError('');
    try {
      onGuardado(await fiscalApi.guardarDatos({ ...datos, revisado }));
      setRevisado(false);
    } catch (fallo) {
      setError(fallo.message || 'No se pudieron guardar los datos.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <form noValidate onSubmit={guardar}>
      <Seccion titulo="Quién factura" detalle="Sale en cada factura. Las ya emitidas no cambian.">
        <Campo etiqueta="Razón social" maxLength={150} {...campo('razonSocial')} />
        <Campo etiqueta="RUC o cédula" maxLength={40} {...campo('identificacion')} />
        <Campo etiqueta="Dirección" ancho maxLength={250} {...campo('direccion')} />
        <Campo etiqueta="Teléfono" opcional maxLength={40} {...campo('telefono')} />
        <Campo etiqueta="Nombre del impuesto" maxLength={20} ayuda={tasa == null ? 'Falta guardar el porcentaje en Gimnasio y marca.' : `Hoy se cobra ${tasa} %. Se cambia en Gimnasio y marca.`} {...campo('nombreImpuesto')} />
        <Campo etiqueta="Leyenda al pie" opcional ancho como="textarea" rows={2} maxLength={500} ayuda="El texto que tu contador pida que lleve." {...campo('leyenda')} />
        <Campo etiqueta="Contador que revisó" opcional={!revisado} maxLength={120} {...campo('contador')} />
        <label className="pantalla-casilla es-ancho">
          <input type="checkbox" checked={revisado} onChange={(e) => setRevisado(e.target.checked)} />
          <span>Mi contador revisó estos datos y el formato de la factura<small>Queda guardado que lo confirmaste tú. Cada vez que cambies un dato hay que confirmarlo de nuevo.</small></span>
        </label>
        {error && <div className="es-ancho"><Aviso tipo="error">{error}</Aviso></div>}
        <div className="es-ancho"><Boton type="submit" principal={!inicial?.revisadoEn} disabled={guardando}>{guardando ? 'Guardando…' : revisado ? 'Guardar y activar' : 'Guardar datos'}</Boton></div>
      </Seccion>
    </form>
  );
};

const DialogoSerie = ({ serie, onCerrar, onGuardada }) => {
  const [datos, setDatos] = useState({
    serie: serie.serie || '', autorizacion: serie.autorizacion || '', desde: serie.desde ?? '', hasta: serie.hasta ?? '',
    siguiente: serie.siguiente ?? '', vence: serie.vence || '',
  });
  const [error, setError] = useState('');
  const [guardando, setGuardando] = useState(false);
  const campo = (name) => ({ value: datos[name], autoComplete: 'off', onChange: (e) => { setDatos({ ...datos, [name]: e.target.value }); setError(''); } });
  const numero = (valor) => (valor === '' ? null : Number(valor));

  const guardar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    if (!datos.autorizacion.trim() || datos.desde === '' || datos.hasta === '') {
      setError('Escribe la autorización y desde qué número hasta cuál.');
      return;
    }
    setGuardando(true);
    try {
      onGuardada(await fiscalApi.guardarSerie(serie.sucursalId, {
        serie: datos.serie.trim(), autorizacion: datos.autorizacion.trim(), desde: numero(datos.desde), hasta: numero(datos.hasta),
        siguiente: numero(datos.siguiente), vence: datos.vence || null,
      }));
    } catch (fallo) {
      setError(fallo.message || 'No se pudo guardar la numeración.');
      setGuardando(false);
    }
  };

  return (
    <Dialogo titulo={`Numeración de ${serie.sucursal}`} detalle="Cópiala de la autorización que te dieron." onCerrar={onCerrar}>
      <form noValidate onSubmit={guardar} className="grid gap-4 sm:grid-cols-2">
        <Campo etiqueta="Número de autorización" maxLength={80} data-foco-inicial {...campo('autorizacion')} />
        <Campo etiqueta="Serie" opcional maxLength={10} {...campo('serie')} />
        <Campo etiqueta="Desde el número" type="number" min="1" inputMode="numeric" {...campo('desde')} />
        <Campo etiqueta="Hasta el número" type="number" min="1" inputMode="numeric" {...campo('hasta')} />
        <Campo etiqueta="Siguiente factura" opcional type="number" min="1" inputMode="numeric" ayuda="Si ya usaste algunos. Vacío, empieza en el primero." {...campo('siguiente')} />
        <Campo etiqueta="Vence" opcional type="date" {...campo('vence')} />
        {error && <div className="sm:col-span-2"><Aviso tipo="error">{error}</Aviso></div>}
        <div className="pantalla-dialogo-pie sm:col-span-2">
          <Boton onClick={onCerrar}>Cancelar</Boton>
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Guardando…' : 'Guardar numeración'}</Boton>
        </div>
      </form>
    </Dialogo>
  );
};

const Emitidas = ({ onAnulada }) => {
  const [mes, setMes] = useState(() => hoyLocal().slice(0, 7));
  const [facturas, setFacturas] = useState([]);
  const [porAnular, setPorAnular] = useState(null);
  const cargar = useCallback(async () => {
    const ultimoDia = new Date(Date.UTC(Number(mes.slice(0, 4)), Number(mes.slice(5)), 0)).getUTCDate();
    setFacturas(await fiscalApi.facturas(`${mes}-01`, `${mes}-${ultimoDia}`));
  }, [mes]);
  const carga = useCarga(cargar);

  return (
    <>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <h3 className="text-[1.0625rem] font-bold">Facturas emitidas</h3>
        <Campo etiqueta="Mes" type="month" value={mes} max={hoyLocal().slice(0, 7)} onChange={(e) => e.target.value && setMes(e.target.value)} />
      </div>
      <Lista
        carga={carga}
        nombre="facturas"
        etiqueta="Facturas emitidas"
        columnas={[
          { id: 'numero', titulo: 'Factura', principal: true, celda: (f) => <><strong>{numeroFiscal(f)}</strong><small>{f.cliente}</small></> },
          { id: 'fecha', titulo: 'Emitida', celda: (f) => <>{fechaYHora(f.emitidaEn)}<small>{f.emitidaPor}</small></> },
          { id: 'total', titulo: 'Total', celda: (f) => formatearMoneda(f.total, f.moneda) },
          { id: 'estado', titulo: 'Estado', celda: (f) => <><Estado>{f.anuladaEn ? 'Anulada' : 'Vigente'}</Estado>{f.anuladaMotivo && <small>{f.anuladaMotivo}</small>}</> },
          {
            id: 'acciones',
            titulo: 'Acciones',
            silueta: 'boton',
            celda: (f) => (
              <span className="flex flex-wrap gap-2">
                <Boton icono={Printer} aria-label={`Imprimir la factura ${numeroFiscal(f)}`} onClick={() => imprimirFacturaFiscal(f)}>Imprimir</Boton>
                {!f.anuladaEn && <Boton aria-label={`Anular la factura ${numeroFiscal(f)}`} onClick={() => setPorAnular(f)}>Anular</Boton>}
              </span>
            ),
          },
        ]}
        filas={facturas}
        total={facturas.length}
        vacio={{ icono: FileText, titulo: 'No hay facturas este mes', detalle: 'Se emiten desde cada cobro, en Membresías › Renovaciones y en Tienda › Ventas.' }}
      />
      {porAnular && (
        <DialogoConfirmar
          titulo={`Anular la factura ${numeroFiscal(porAnular)}`}
          mensaje="El cobro sigue igual y se puede facturar otra vez, con otro número. Este número queda usado."
          textoConfirmar="Anular factura"
          campo={{ etiqueta: 'Motivo', minLength: 3, maxLength: 255, ayuda: 'Por ejemplo: el RUC del cliente estaba mal.' }}
          onConfirmar={async (motivo) => {
            await fiscalApi.anular(porAnular.id, motivo);
            onAnulada(`Factura ${numeroFiscal(porAnular)} anulada.`);
            setPorAnular(null);
            await carga.recargar();
          }}
          onCancelar={() => setPorAnular(null)}
        />
      )}
    </>
  );
};

export default Facturacion;
