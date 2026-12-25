import { useCallback, useEffect, useRef, useState } from 'react';
import { History, Lock, RefreshCw } from 'lucide-react';
import { cajaApi, sucursalesApi } from '../services/api';
import { formatearMoneda, useConfiguracionApp } from '../utils/configuracionApp';
import { useALaVista } from '../utils/useALaVista';
import { useCarga } from '../utils/useCarga';
import { useEnvios } from '../utils/envios';
import { plural } from '../utils/textos';
import { AvisoCarga, ErrorCarga, Lista } from '../components/pantalla/Estados';
import { Aviso, Boton, Campo, Dialogo, Encabezado, Pantalla, Tabla, enfocarPrimerError } from '../components/pantalla/Pantalla';
import './cierreCaja.css';

const VACIO = { fondo: '', contado: '', nota: '' };
const enCentavos = (valor) => Math.round(Number(valor || 0) * 100);
const fecha = (valor) => (valor ? new Date(valor).toLocaleString('es-NI', { dateStyle: 'medium', timeStyle: 'short' }) : '');

const textoDiferencia = (centavos, formatear) => {
  if (!centavos) return 'Cuadra';
  return `${centavos < 0 ? 'Faltan' : 'Sobran'} ${formatear(Math.abs(centavos) / 100)}`;
};

/**
 * Cerrar la caja: lo cobrado desde el último cierre, por método, contra lo que se contó en efectivo.
 * Recepción ve la de su sucursal; administración (`conSucursal`) elige cuál.
 */
const CierreCaja = ({ conSucursal = false }) => {
  const configuracion = useConfiguracionApp();
  const formatear = (valor) => formatearMoneda(valor, configuracion.currency);
  const enviar = useEnvios('caja');
  const [sucursales, setSucursales] = useState([]);
  const [elegida, setElegida] = useState('');
  const [caja, setCaja] = useState(null);
  const [cierres, setCierres] = useState([]);
  const [datos, setDatos] = useState(VACIO);
  const [errores, setErrores] = useState({});
  const [mensaje, setMensaje] = useState(null);
  const [guardando, setGuardando] = useState(false);
  const [abierto, setAbierto] = useState(null);
  const refAviso = useALaVista(mensaje);
  const formulario = useRef(null);

  const cargar = useCallback(async () => {
    const [actual, anteriores] = await Promise.all([cajaApi.abierta(elegida || undefined), cajaApi.cierres(elegida || undefined)]);
    setCaja(actual);
    setCierres(anteriores);
  }, [elegida]);
  const carga = useCarga(cargar);

  useEffect(() => {
    if (!conSucursal) return;
    // Sin la lista se sigue viendo la caja principal.
    sucursalesApi.listar().then(setSucursales).catch(() => {});
  }, [conSucursal]);

  const cambiar = (campo) => (evento) => {
    setDatos((actual) => ({ ...actual, [campo]: evento.target.value }));
    setErrores((actual) => ({ ...actual, [campo]: undefined }));
  };

  const esperado = enCentavos(caja?.efectivo) + enCentavos(datos.fondo);
  const diferencia = datos.contado === '' ? null : enCentavos(datos.contado) - esperado;

  const cerrar = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    const nuevos = {};
    if (datos.contado === '' || Number(datos.contado) < 0) nuevos.contado = 'Escribe cuánto efectivo contaste.';
    if (Number(datos.fondo) < 0) nuevos.fondo = 'El fondo no puede ser negativo.';
    if (!nuevos.contado && diferencia !== 0 && !datos.nota.trim()) nuevos.nota = 'Escribe qué pasó con la diferencia.';
    setErrores(nuevos);
    if (Object.keys(nuevos).length) {
      enfocarPrimerError(formulario.current);
      return;
    }
    setGuardando(true);
    setMensaje(null);
    try {
      const cierre = await enviar(caja.sucursalId, (clave) => cajaApi.cerrar({
        sucursalId: caja.sucursalId, fondo: Number(datos.fondo || 0), contado: Number(datos.contado), nota: datos.nota.trim() || null,
      }, clave));
      setDatos(VACIO);
      setMensaje({ tipo: 'exito', texto: `Caja cerrada. ${textoDiferencia(enCentavos(cierre.diferencia), formatear)}.` });
      await carga.recargar();
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo cerrar la caja.' });
      // Si se cobró algo mientras se contaba, lo esperado ya cambió.
      if (error.status) await carga.recargar();
    } finally {
      setGuardando(false);
    }
  };

  return (
    <Pantalla>
      <Encabezado titulo="Cierre de caja" detalle="Compara lo cobrado con el dinero que hay en caja.">
        <Boton icono={RefreshCw} onClick={carga.reintentar}>Actualizar</Boton>
      </Encabezado>
      {mensaje && <div ref={refAviso} className="scroll-mt-20"><Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso></div>}

      {conSucursal && sucursales.length > 1 && (
        <Campo etiqueta="Sucursal" como="select" value={elegida || caja?.sucursalId || ''} onChange={(evento) => { setElegida(evento.target.value); setDatos(VACIO); setErrores({}); setMensaje(null); }}>
          {sucursales.map((sucursal) => <option key={sucursal.id} value={sucursal.id}>{sucursal.nombre}</option>)}
        </Campo>
      )}

      {carga.estado === 'error' && <ErrorCarga titulo="No se pudo cargar la caja" detalle={carga.detalle} onReintentar={carga.reintentar} />}
      {carga.estado === 'cargando' && <AvisoCarga>Cargando la caja…</AvisoCarga>}
      {carga.estado === 'listo' && caja && (
        <form ref={formulario} noValidate onSubmit={cerrar} className="caja">
          <section className="pantalla-panel" aria-labelledby="caja-cobrado">
            <h3 id="caja-cobrado">{caja.sucursal}</h3>
            <p className="pantalla-nota">Desde {fecha(caja.desde)} · {plural(caja.registros, 'registro', 'registros')}</p>
            <PorMetodo metodos={caja.metodos} formatear={formatear} />
          </section>
          {caja.registros > 0 ? (
            <section className="pantalla-panel caja-contar" aria-labelledby="caja-contar">
              <h3 id="caja-contar">Contar el efectivo</h3>
              <Campo etiqueta="Fondo con que empezó la caja" type="number" inputMode="decimal" min="0" step="0.01" value={datos.fondo} error={errores.fondo}
                ayuda="El dinero para dar vuelto. Si no hubo, déjalo vacío." onChange={cambiar('fondo')} />
              <dl>
                <div><dt>Debería haber</dt><dd>{formatear(esperado / 100)}</dd></div>
              </dl>
              <Campo etiqueta="Efectivo contado" type="number" inputMode="decimal" min="0" step="0.01" value={datos.contado} error={errores.contado}
                ayuda="Todo lo que hay en caja, con el fondo." onChange={cambiar('contado')} />
              {diferencia !== null && (
                <p role="status" aria-label="Diferencia" className={`caja-diferencia ${diferencia ? 'es-distinta' : ''}`}>{textoDiferencia(diferencia, formatear)}</p>
              )}
              <Campo etiqueta="Nota" como="textarea" rows={2} maxLength={255} opcional={!diferencia} value={datos.nota} error={errores.nota} onChange={cambiar('nota')} />
              <Boton type="submit" principal icono={Lock} aria-disabled={guardando}>{guardando ? 'Cerrando…' : 'Cerrar caja'}</Boton>
            </section>
          ) : (
            <p className="pantalla-panel pantalla-nota">No hay cobros ni gastos desde el último cierre.</p>
          )}
        </form>
      )}

      {carga.estado !== 'error' && (
        <>
          <h3 className="caja-subtitulo">Cierres anteriores</h3>
          <Lista
            carga={carga}
            nombre="cierres"
            etiqueta="Cierres anteriores"
            columnas={[
              { id: 'fecha', titulo: 'Cerrada', principal: true, celda: (cierre) => <strong>{fecha(cierre.hasta)}</strong> },
              { id: 'esperado', titulo: 'Esperado', celda: (cierre) => formatear(cierre.esperado) },
              { id: 'contado', titulo: 'Contado', celda: (cierre) => formatear(cierre.contado) },
              { id: 'diferencia', titulo: 'Diferencia', celda: (cierre) => textoDiferencia(enCentavos(cierre.diferencia), formatear) },
              { id: 'accion', titulo: 'Detalle', silueta: 'boton', celda: (cierre) => <Boton aria-label={`Ver el cierre del ${fecha(cierre.hasta)}`} onClick={() => setAbierto(cierre)}>Ver</Boton> },
            ]}
            filas={cierres}
            total={cierres.length}
            vacio={{ icono: History, titulo: 'Todavía no hay cierres', detalle: 'Aquí quedan guardados para consultarlos.' }}
          />
        </>
      )}
      {abierto && <DetalleCierre cierre={abierto} formatear={formatear} onCerrar={() => setAbierto(null)} />}
    </Pantalla>
  );
};

const PorMetodo = ({ metodos, formatear }) => {
  const dinero = (id, titulo) => ({ id, titulo, celda: (fila) => <span className="caja-monto">{formatear(fila[id])}</span> });
  return (
    <Tabla
      etiqueta="Cobrado por método"
      claveDe={(fila) => fila.metodo}
      filas={metodos}
      columnas={[
        { id: 'metodo', titulo: 'Método', principal: true, celda: (fila) => <strong>{fila.metodo}</strong> },
        dinero('ingresos', 'Entró'),
        dinero('gastos', 'Gastos'),
        // Lo anulado después de haberse contado en un cierre anterior.
        ...(metodos.some((fila) => Number(fila.devuelto)) ? [dinero('devuelto', 'Devuelto')] : []),
        dinero('neto', 'Queda'),
      ]}
    />
  );
};

const DetalleCierre = ({ cierre, formatear, onCerrar }) => {
  const [detalle, setDetalle] = useState(null);
  const cargar = useCallback(async () => setDetalle(await cajaApi.cierre(cierre.id)), [cierre.id]);
  const carga = useCarga(cargar);
  return (
    <Dialogo titulo={`Cierre del ${fecha(cierre.hasta)}`} detalle={`${cierre.sucursal} · desde ${fecha(cierre.desde)}`} onCerrar={onCerrar}>
      <dl className="caja-detalle">
        <div><dt>Fondo</dt><dd>{formatear(cierre.fondo)}</dd></div>
        <div><dt>Esperado en efectivo</dt><dd>{formatear(cierre.esperado)}</dd></div>
        <div><dt>Contado</dt><dd>{formatear(cierre.contado)}</dd></div>
        <div><dt>Diferencia</dt><dd>{textoDiferencia(enCentavos(cierre.diferencia), formatear)}</dd></div>
        <div><dt>Cerró</dt><dd>{cierre.cerradoPor}</dd></div>
        {cierre.nota && <div><dt>Nota</dt><dd>{cierre.nota}</dd></div>}
      </dl>
      {carga.estado === 'cargando' && <AvisoCarga>Cargando el detalle…</AvisoCarga>}
      {carga.estado === 'error' && <Aviso tipo="error">No se pudo cargar el detalle por método.</Aviso>}
      {detalle?.metodos && <PorMetodo metodos={detalle.metodos} formatear={formatear} />}
      <Boton onClick={onCerrar}>Cerrar</Boton>
    </Dialogo>
  );
};

export default CierreCaja;
