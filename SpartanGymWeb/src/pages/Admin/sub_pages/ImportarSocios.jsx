import { useCallback, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Download, Mail, Undo2, Upload } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import { AvisoCarga, ErrorCarga } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Encabezado, Pantalla, Tabla } from '../../../components/pantalla/Pantalla';
import { importacionesApi } from '../../../services/api';
import { csvConProblemas, leerArchivoSocios } from '../../../utils/archivoSocios';
import { useEnvios } from '../../../utils/envios';
import { fechaYHora } from '../../../utils/fechaLocal';
import { plural } from '../../../utils/textos';
import { useALaVista } from '../../../utils/useALaVista';
import { useCarga } from '../../../utils/useCarga';

const PROBLEMAS_A_LA_VISTA = 50;
const socios = (n) => plural(n, 'socio', 'socios');

const bajar = (texto, nombre) => {
  const url = URL.createObjectURL(new Blob(['\uFEFF', texto], { type: 'text/csv;charset=utf-8' }));
  const enlace = Object.assign(document.createElement('a'), { href: url, download: nombre });
  enlace.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
};

/** Pasa a los socios de un gimnasio que ya funciona desde su Excel. Primero se revisa; después se guarda. */
const ImportarSocios = () => {
  const [anteriores, setAnteriores] = useState([]);
  const [lectura, setLectura] = useState(null);
  const [ocupado, setOcupado] = useState('');
  const [aviso, setAviso] = useState(null);
  const [pregunta, setPregunta] = useState(null);
  const archivoRef = useRef(null);
  const avisoRef = useALaVista(aviso);
  const enviar = useEnvios('importar-socios');
  const carga = useCarga(useCallback(async () => setAnteriores(await importacionesApi.listar()), []));

  const elegir = async (evento) => {
    const archivo = evento.target.files?.[0];
    // Vacío, el mismo archivo ya corregido se puede volver a elegir.
    evento.target.value = '';
    if (!archivo) return;
    setLectura(null);
    setAviso(null);
    setOcupado('Revisando el archivo…');
    try {
      const { filas, lineas } = await leerArchivoSocios(archivo);
      const datos = { archivo: archivo.name.slice(-120), filas };
      setLectura({ datos, lineas, revision: await importacionesApi.revisar(datos) });
    } catch (error) {
      setAviso({ tipo: 'error', texto: error.message || 'No se pudo revisar el archivo.' });
    } finally {
      setOcupado('');
    }
  };

  const importar = async () => {
    setOcupado('Importando…');
    setAviso(null);
    try {
      const hecha = await enviar('archivo', (clave) => importacionesApi.importar(lectura.datos, clave));
      setLectura(null);
      setAviso({ texto: `${hecha.importados === 1 ? 'Se importó' : 'Se importaron'} ${socios(hecha.importados)}. Puedes deshacerlo durante 24 horas.` });
      await carga.recargar();
    } catch (error) {
      setAviso({ tipo: 'error', texto: error.message || 'No se pudo importar.' });
    } finally {
      setOcupado('');
    }
  };

  const responder = async () => {
    const { accion, importacion } = pregunta;
    await importacionesApi[accion](importacion.id);
    setPregunta(null);
    setAviso({ texto: accion === 'deshacer' ? 'Importación deshecha.' : 'Los correos van en camino. Pueden tardar unos minutos.' });
    await carga.recargar();
  };

  const columnas = [
    { id: 'archivo', titulo: 'Archivo', principal: true, celda: (i) => <><strong>{i.archivo}</strong><small>{fechaYHora(i.creadaEn)}</small></> },
    { id: 'importados', titulo: 'Socios', celda: (i) => i.importados },
    {
      id: 'estado', titulo: 'Estado',
      celda: (i) => (i.deshechaEn ? 'Deshecha' : i.invitadosEn ? 'Invitados por correo' : 'Importada'),
    },
    {
      id: 'acciones', titulo: 'Acciones',
      celda: (i) => !i.deshechaEn && (
        <div className="pantalla-acciones">
          {!i.invitadosEn && <Boton icono={Mail} onClick={() => setPregunta({ accion: 'invitar', importacion: i })}>Invitar por correo</Boton>}
          {i.sePuedeDeshacer && <Boton icono={Undo2} onClick={() => setPregunta({ accion: 'deshacer', importacion: i })}>Deshacer</Boton>}
        </div>
      ),
    },
  ];

  return (
    <Pantalla>
      <Link to="/admin/socios" className="pantalla-volver"><ArrowLeft size={18} aria-hidden="true" /> Socios</Link>
      <Encabezado titulo="Importar socios" detalle="Pasa a tus socios desde un Excel, con su plan y el día en que vence. No se cobra nada ni entra dinero en Finanzas." />

      <div ref={avisoRef}>{aviso && <Aviso tipo={aviso.tipo}>{aviso.texto}</Aviso>}</div>

      <section className="pantalla-panel grid gap-4" aria-labelledby="importar-archivo">
        <h3 id="importar-archivo">Tu archivo</h3>
        <p className="pantalla-nota">
          Necesita nombres, apellidos, cédula y correo. El teléfono, la sucursal, el plan y el vencimiento son opcionales.
          El plan va escrito igual que en Membresías.
        </p>
        <div className="pantalla-acciones">
          <a className="pantalla-boton" href="/plantilla-socios.xlsx" download><Download size={18} aria-hidden="true" /> Descargar plantilla</a>
          <Boton principal={!lectura} icono={Upload} disabled={Boolean(ocupado)} onClick={() => archivoRef.current?.click()}>
            {lectura ? 'Elegir otro archivo' : 'Elegir archivo'}
          </Boton>
          <input ref={archivoRef} type="file" accept=".xlsx,.csv" aria-label="Archivo de socios" tabIndex={-1} className="sr-only" onChange={elegir} />
        </div>
        <p role="status" className="pantalla-nota empty:sr-only">{ocupado}</p>
      </section>

      {lectura && <Revision {...lectura} ocupado={Boolean(ocupado)} onImportar={importar} />}

      <section className="pantalla-panel grid gap-4" aria-labelledby="importar-anteriores" aria-busy={carga.estado === 'cargando'}>
        <h3 id="importar-anteriores">Importaciones anteriores</h3>
        {carga.estado === 'cargando' && <AvisoCarga>Cargando las importaciones…</AvisoCarga>}
        {carga.estado === 'error' && <ErrorCarga titulo="No se pudieron cargar las importaciones" detalle={carga.detalle} onReintentar={carga.reintentar} />}
        {carga.estado === 'listo' && (anteriores.length
          ? <Tabla etiqueta="Importaciones anteriores" columnas={columnas} filas={anteriores} />
          : <p className="pantalla-nota">Todavía no has importado ningún archivo.</p>)}
      </section>

      {pregunta?.accion === 'deshacer' && (
        <DialogoConfirmar
          titulo="¿Deshacer esta importación?"
          mensaje={`Se quitan los socios que vinieron en ${pregunta.importacion.archivo}. Los que ya tenías no se tocan.`}
          textoConfirmar={`Quitar ${socios(pregunta.importacion.importados)}`}
          onConfirmar={responder}
          onCancelar={() => setPregunta(null)}
        />
      )}
      {pregunta?.accion === 'invitar' && (
        <DialogoConfirmar
          titulo="¿Invitar a estos socios?"
          mensaje="Cada uno recibe un correo para poner su contraseña y entrar a la app. Se envía una sola vez y después ya no podrás deshacer la importación."
          textoConfirmar={`Escribir a ${socios(pregunta.importacion.importados)}`}
          onConfirmar={responder}
          onCancelar={() => setPregunta(null)}
        />
      )}
    </Pantalla>
  );
};

const Revision = ({ datos, lineas, revision, ocupado, onImportar }) => {
  const { entran, vencidas, sinMembresia, problemas, aviso } = revision;
  return (
    <section className="pantalla-panel grid gap-4" aria-labelledby="importar-revision">
      <div>
        <h3 id="importar-revision">{entran === 0 ? 'Todavía no entra ningún socio' : `${entran === 1 ? 'Entra' : 'Entran'} ${socios(entran)}`}</h3>
        <p className="pantalla-nota">{datos.archivo}. Todavía no se ha guardado nada.</p>
      </div>
      {(vencidas > 0 || sinMembresia > 0) && (
        <ul className="pantalla-nota list-disc pl-5">
          {vencidas > 0 && <li>{socios(vencidas)} con la membresía ya vencida.</li>}
          {sinMembresia > 0 && <li>{socios(sinMembresia)} sin plan ni vencimiento: entran sin membresía.</li>}
        </ul>
      )}
      {aviso && <Aviso tipo="error">{aviso}</Aviso>}
      {problemas.length > 0 && (
        <>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h4 className="font-bold">{plural(problemas.length, 'fila no entra', 'filas no entran')}</h4>
            <Boton icono={Download} onClick={() => bajar(csvConProblemas(datos.filas, problemas), 'socios-por-corregir.csv')}>Descargar para corregir</Boton>
          </div>
          <Tabla
            etiqueta="Filas que no entran"
            claveDe={({ fila }) => fila}
            columnas={[
              { id: 'linea', titulo: 'Fila', principal: true, celda: ({ fila }) => <strong>Línea {lineas[fila - 1]}</strong> },
              { id: 'socio', titulo: 'Socio', celda: ({ fila }) => [datos.filas[fila - 1]?.nombres, datos.filas[fila - 1]?.apellidos].filter(Boolean).join(' ') || 'Sin nombre' },
              { id: 'motivo', titulo: 'Qué corregir', celda: ({ motivo }) => motivo },
            ]}
            filas={problemas.slice(0, PROBLEMAS_A_LA_VISTA)}
          />
          {problemas.length > PROBLEMAS_A_LA_VISTA && <p className="pantalla-nota">Aquí ves las primeras {PROBLEMAS_A_LA_VISTA}. Las demás están en el archivo para corregir.</p>}
        </>
      )}
      {entran > 0 && (
        <div className="pantalla-acciones">
          <Boton principal icono={Upload} disabled={ocupado || Boolean(aviso)} onClick={onImportar}>Importar {socios(entran)}</Boton>
        </div>
      )}
    </section>
  );
};

export default ImportarSocios;
