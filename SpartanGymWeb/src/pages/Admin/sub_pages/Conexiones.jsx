import { useCallback, useState } from 'react';
import { Copy, DoorOpen, Plug, Trash2 } from 'lucide-react';
import DialogoConfirmar from '../../../components/DialogoConfirmar';
import { Lista } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Campo, Dialogo, Encabezado, Pantalla } from '../../../components/pantalla/Pantalla';
import { clavesApi, sucursalesApi } from '../../../services/api';
import { useALaVista } from '../../../utils/useALaVista';
import { fechaYHora } from '../../../utils/fechaLocal';
import { useCarga } from '../../../utils/useCarga';
import './conexiones.css';

const raizApi = () => new URL(import.meta.env.VITE_API_BASE_URL || '/api', window.location.origin).href.replace(/\/$/, '');

/** Las claves con que entran los torniquetes y puertas, y los otros sistemas del gimnasio. */
const Conexiones = () => {
  const [claves, setClaves] = useState([]);
  const [sucursales, setSucursales] = useState([]);
  const [mensaje, setMensaje] = useState(null);
  const [creando, setCreando] = useState(null);
  const [creada, setCreada] = useState(null);
  const [porQuitar, setPorQuitar] = useState(null);
  const refAviso = useALaVista(mensaje);

  const cargar = useCallback(async () => {
    const [lista, sedes] = await Promise.all([clavesApi.listar(), sucursalesApi.listar()]);
    setClaves(lista);
    setSucursales(sedes);
  }, []);
  const carga = useCarga(cargar);
  const abrir = (tipo) => { setMensaje(null); setCreando(tipo); };

  return (
    <Pantalla>
      <Encabezado titulo="Puertas y sistemas" detalle="Cada puerta y cada sistema entra con su propia clave. Si una se pierde, se quita sin afectar a las demás." />
      {mensaje && <div ref={refAviso} className="scroll-mt-20"><Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso></div>}

      <div className="conexiones">
        <section className="pantalla-panel" aria-labelledby="conexiones-puerta">
          <h3 id="conexiones-puerta"><DoorOpen size={20} aria-hidden="true" /> Torniquete o puerta</h3>
          <p>Abre con el código QR que el socio muestra en su app, y su entrada queda registrada. Hace falta un lector de QR, un relé que abra la puerta y una computadora pequeña junto a ellos con internet.</p>
          <Boton principal disabled={carga.estado !== 'listo'} onClick={() => abrir('PUERTA')}>Agregar puerta</Boton>
        </section>
        <section className="pantalla-panel" aria-labelledby="conexiones-sistema">
          <h3 id="conexiones-sistema"><Plug size={20} aria-hidden="true" /> Otro sistema</h3>
          <p>Para que tu contabilidad u otro programa lea socios, cobros y entradas. Solo lee: con esta clave no se cambia nada.</p>
          <Boton disabled={carga.estado !== 'listo'} onClick={() => abrir('SISTEMA')}>Crear clave</Boton>
        </section>
      </div>

      <Lista
        carga={carga}
        nombre="claves"
        etiqueta="Claves"
        columnas={[
          { id: 'nombre', titulo: 'Nombre', principal: true, ancho: '26%', celda: (c) => <><strong>{c.nombre}</strong><small>Termina en {c.terminaEn}</small></> },
          { id: 'tipo', titulo: 'Para', celda: (c) => (c.tipo === 'PUERTA' ? `Puerta de ${c.sucursal}${c.todasLasSucursales ? ', socios de todas' : ''}` : 'Otro sistema') },
          { id: 'usada', titulo: 'Última conexión', celda: (c) => (c.usadaEn ? fechaYHora(c.usadaEn) : 'Todavía no se conecta') },
          { id: 'accion', titulo: 'Acción', silueta: 'boton', celda: (c) => <Boton icono={Trash2} aria-label={`Quitar la clave ${c.nombre}`} onClick={() => { setMensaje(null); setPorQuitar(c); }}>Quitar</Boton> },
        ]}
        filas={claves}
        total={claves.length}
        vacio={{ icono: Plug, titulo: 'Todavía no hay nada conectado', detalle: 'Aquí verás cada puerta y cada sistema, y cuándo se conectó por última vez.' }}
      />

      {creando && (
        <CrearClave
          tipo={creando}
          sucursales={sucursales}
          onCerrar={() => setCreando(null)}
          onCreada={async (clave) => { setCreando(null); setCreada(clave); await carga.recargar(); }}
        />
      )}
      {creada && <ClaveCreada clave={creada} onCerrar={() => setCreada(null)} />}
      {porQuitar && (
        <DialogoConfirmar
          titulo={`¿Quitar la clave ${porQuitar.nombre}?`}
          mensaje={porQuitar.tipo === 'PUERTA' ? 'Esa puerta deja de abrir con el código en ese momento.' : 'Ese sistema deja de leer datos en ese momento.'}
          textoConfirmar="Sí, quitar"
          onConfirmar={async () => {
            await clavesApi.quitar(porQuitar.id);
            setMensaje({ tipo: 'exito', texto: `Clave «${porQuitar.nombre}» quitada.` });
            setPorQuitar(null);
            await carga.recargar();
          }}
          onCancelar={() => setPorQuitar(null)}
        />
      )}
    </Pantalla>
  );
};

const CrearClave = ({ tipo, sucursales, onCerrar, onCreada }) => {
  const puerta = tipo === 'PUERTA';
  const [datos, setDatos] = useState({ nombre: '', sucursalId: sucursales[0]?.id || '', todasLasSucursales: false });
  const [error, setError] = useState('');
  const [guardando, setGuardando] = useState(false);

  const crear = async (evento) => {
    evento.preventDefault();
    if (guardando) return;
    if (datos.nombre.trim().length < 2) {
      setError('Escribe un nombre para reconocerla.');
      return;
    }
    setGuardando(true);
    try {
      await onCreada(await clavesApi.crear({
        tipo, nombre: datos.nombre.trim(), sucursalId: puerta ? datos.sucursalId : null, todasLasSucursales: puerta && datos.todasLasSucursales,
      }));
    } catch (fallo) {
      setError(fallo.message || 'No se pudo crear la clave.');
      setGuardando(false);
    }
  };

  return (
    <Dialogo titulo={puerta ? 'Agregar puerta' : 'Crear clave para otro sistema'} onCerrar={onCerrar}>
      <form noValidate onSubmit={crear} className="grid gap-4">
        <Campo etiqueta="Nombre" maxLength={80} autoComplete="off" data-foco-inicial value={datos.nombre} error={error}
          ayuda={puerta ? 'Por ejemplo: Torniquete de la entrada.' : 'Por ejemplo: Contabilidad.'}
          onChange={(e) => { setDatos({ ...datos, nombre: e.target.value }); setError(''); }} />
        {puerta && (
          <>
            <Campo etiqueta="Sucursal" como="select" value={datos.sucursalId} onChange={(e) => setDatos({ ...datos, sucursalId: e.target.value })}>
              {sucursales.map((s) => <option key={s.id} value={s.id}>{s.nombre}</option>)}
            </Campo>
            {sucursales.length > 1 && (
              <label className="pantalla-casilla">
                <input type="checkbox" checked={datos.todasLasSucursales} onChange={(e) => setDatos({ ...datos, todasLasSucursales: e.target.checked })} />
                <span>Dejar pasar a socios de todas las sucursales<small>Si no, solo abre a los de esta.</small></span>
              </label>
            )}
          </>
        )}
        <div className="pantalla-dialogo-pie">
          <Boton onClick={onCerrar}>Cancelar</Boton>
          <Boton type="submit" principal disabled={guardando}>{guardando ? 'Creando…' : 'Crear clave'}</Boton>
        </div>
      </form>
    </Dialogo>
  );
};

const ClaveCreada = ({ clave, onCerrar }) => {
  const [aviso, setAviso] = useState('');
  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(clave.clave);
      setAviso('Copiada.');
    } catch {
      setAviso('No se pudo copiar: selecciónala y cópiala a mano.');
    }
  };
  return (
    <Dialogo titulo={`Clave de ${clave.nombre}`} detalle="Cópiala ahora: no se vuelve a mostrar. Quien la tenga puede usarla, así que no la mandes por grupos." onCerrar={onCerrar}>
      <dl className="conexiones-datos">
        <div><dt>Clave</dt><dd><code>{clave.clave}</code></dd></div>
        <div><dt>Dirección de la API</dt><dd><code>{raizApi()}</code></dd></div>
      </dl>
      <p role="status" className="pantalla-nota">{aviso}</p>
      <div className="pantalla-dialogo-pie">
        <Boton icono={Copy} onClick={copiar}>Copiar clave</Boton>
        <Boton principal onClick={onCerrar}>Ya la guardé</Boton>
      </div>
    </Dialogo>
  );
};

export default Conexiones;
