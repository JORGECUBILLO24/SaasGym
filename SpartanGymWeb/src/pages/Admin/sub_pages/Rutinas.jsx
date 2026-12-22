import { useCallback, useEffect, useMemo, useState } from 'react';
import { Copy, ImagePlus, Plus } from 'lucide-react';
import { Aviso, Boton, Buscar, Encabezado, Filtros, Opciones, Pantalla, Tabla } from '../../../components/pantalla/Pantalla';
import { catalogoApi, personalApi, rutinasApi, sociosApi } from '../../../services/api';
import { normalizar } from '../../../utils/busquedaEjercicios';
import { prepararImagen } from '../../../utils/imagen';
import { textoVisible } from '../../../utils/textos';
import EditorRutina from './EditorRutina';
import { construirPayload, crearDesdeRutina, crearFormulario } from './rutinasFormulario';
import './rutinas.css';

// Una rutina para todos crea una por socio: se muestran de a pocas.
const POR_PAGINA = 20;

const fechaCorta = (fecha) => {
  const partes = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(fecha || ''));
  if (!partes) return 'Sin fecha';
  return new Date(Number(partes[1]), Number(partes[2]) - 1, Number(partes[3]))
    .toLocaleDateString('es-NI', { day: 'numeric', month: 'short', year: 'numeric' });
};

const prepararPortada = async (archivo) => {
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(archivo.type)) throw new Error('Elige una foto JPG, PNG o WebP.');
  let imagen = await prepararImagen(archivo, { maxLado: 1200, calidad: 0.8 });
  if (imagen.length > 690000) imagen = await prepararImagen(archivo, { maxLado: 900, calidad: 0.65 });
  if (imagen.length > 690000) throw new Error('La foto es demasiado grande. Elige otra imagen.');
  return imagen;
};

const Rutinas = () => {
  const [datos, setDatos] = useState({ socios: [], personal: [], ejercicios: [], rutinas: [] });
  const [formulario, setFormulario] = useState(null);
  const [editando, setEditando] = useState(false);
  const [mensaje, setMensaje] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [guardando, setGuardando] = useState(false);
  const [consulta, setConsulta] = useState('');
  const [alcance, setAlcance] = useState('todas');
  const [visibles, setVisibles] = useState(POR_PAGINA);

  const cargarDatos = useCallback(async () => {
    const [socios, personal, ejercicios, rutinas] = await Promise.all([
      sociosApi.listar(), personalApi.listar(), catalogoApi.ejercicios(), rutinasApi.listar(),
    ]);
    setDatos({ socios, personal: personal.filter((p) => p.activo !== false), ejercicios, rutinas });
  }, []);

  useEffect(() => {
    Promise.resolve()
      .then(cargarDatos)
      .catch(() => setMensaje({ tipo: 'error', texto: 'No se pudieron cargar las rutinas. Revisa tu conexión y recarga la página.' }))
      .finally(() => setCargando(false));
  }, [cargarDatos]);

  const entrenadores = useMemo(
    () => datos.personal.filter((p) => ['ROLE_ENTRENADOR', 'ROLE_ADMIN'].includes(p.rol))
      .sort((a, b) => Number(b.rol === 'ROLE_ENTRENADOR') - Number(a.rol === 'ROLE_ENTRENADOR')),
    [datos.personal],
  );
  const entrenador = entrenadores[0]?.id || '';

  const abrir = (nuevo) => {
    setMensaje(null);
    // Si se volvió a la lista a medias, lo que estaba escrito sigue ahí.
    setFormulario((actual) => nuevo || actual || crearFormulario(entrenador));
    setEditando(true);
  };

  const subirPortada = async (archivo, rutinaId) => {
    if (!archivo) return;
    setMensaje(null);
    try {
      const imagenUrl = await prepararPortada(archivo);
      if (!rutinaId) {
        setFormulario((actual) => ({ ...actual, imagenUrl }));
        return;
      }
      await rutinasApi.actualizarImagen(rutinaId, imagenUrl);
      setDatos((actual) => ({ ...actual, rutinas: actual.rutinas.map((r) => (r.id === rutinaId ? { ...r, imagenUrl } : r)) }));
      setMensaje({ tipo: 'exito', texto: 'Portada actualizada. Se mostrará al sincronizar la app.' });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo guardar la portada.' });
    }
  };

  const guardar = async () => {
    setMensaje(null);
    setGuardando(true);
    try {
      let texto = 'Rutina personal asignada.';
      if (formulario.alcance === 'global') {
        const respuesta = await rutinasApi.crearGlobal(construirPayload(formulario));
        texto = `Rutina global asignada a ${respuesta.rutinasCreadas || 0} socios activos.`;
      } else {
        await rutinasApi.crear(construirPayload(formulario));
      }
      setFormulario(null);
      setEditando(false);
      setMensaje({ tipo: 'exito', texto });
      await cargarDatos().catch(() => setMensaje({ tipo: 'error', texto: `${texto} No se pudo actualizar la lista: recarga la página.` }));
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error.message || 'No se pudo asignar la rutina.' });
    } finally {
      setGuardando(false);
    }
  };

  const filtradas = useMemo(() => {
    const palabras = normalizar(consulta).split(' ').filter(Boolean);
    return datos.rutinas.filter((r) => {
      if (alcance !== 'todas' && Boolean(r.esGlobal) !== (alcance === 'globales')) return false;
      const texto = normalizar([r.nombre, r.objetivo, r.socio, r.entrenador].filter(Boolean).join(' '));
      return palabras.every((p) => texto.includes(p));
    });
  }, [datos.rutinas, consulta, alcance]);

  if (editando) {
    return (
      <EditorRutina
        formulario={formulario}
        onCambio={setFormulario}
        socios={datos.socios}
        entrenadores={entrenadores}
        ejercicios={datos.ejercicios}
        error={mensaje?.tipo === 'error' ? mensaje.texto : ''}
        guardando={guardando}
        onPortada={subirPortada}
        onGuardar={guardar}
        onVolver={() => { setMensaje(null); setEditando(false); }}
      />
    );
  }

  const columnas = [
    {
      id: 'rutina',
      titulo: 'Rutina',
      principal: true,
      celda: (r) => (
        <div className="rutina-celda">
          <label className="rutina-miniatura rutina-archivo">
            {r.imagenUrl ? <img src={r.imagenUrl} alt="" /> : <ImagePlus size={20} aria-hidden="true" />}
            <input type="file" accept="image/jpeg,image/png,image/webp" aria-label={`Cambiar portada de ${r.nombre || 'rutina'}`} onChange={(e) => { subirPortada(e.target.files?.[0], r.id); e.target.value = ''; }} />
          </label>
          <div className="min-w-0">
            <strong>{r.nombre || r.objetivo}</strong>
            <small>{textoVisible(r.tipoRutina) || 'General'} · {r.ejercicios?.length || 0} ejercicios{r.esGlobal ? ' · Para todos' : ''}</small>
          </div>
        </div>
      ),
    },
    { id: 'socio', titulo: 'Socio', celda: (r) => r.socio },
    { id: 'entrenador', titulo: 'Entrenador', celda: (r) => r.entrenador },
    { id: 'fechas', titulo: 'Vigencia', celda: (r) => `${fechaCorta(r.fechaInicio)} al ${fechaCorta(r.fechaFin)}` },
    { id: 'avance', titulo: 'Avance semanal', celda: (r) => <Avance valor={r.progresoSemana} /> },
    {
      id: 'acciones',
      titulo: 'Acciones',
      celda: (r) => <Boton icono={Copy} aria-label={`Usar ${r.nombre || 'esta rutina'} de base`} onClick={() => abrir(crearDesdeRutina(r, entrenador))}>Usar de base</Boton>,
    },
  ];

  return (
    <Pantalla>
      <Encabezado titulo="Rutinas asignadas" detalle="Arma una nueva o usa de base una que ya tengas.">
        <Boton principal icono={Plus} disabled={cargando} onClick={() => abrir()}>Nueva rutina</Boton>
      </Encabezado>
      {mensaje && <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso>}
      {datos.rutinas.length > 0 && (
        <Filtros>
          <Buscar etiqueta="Buscar por rutina, socio o entrenador" valor={consulta} onCambio={(v) => { setConsulta(v); setVisibles(POR_PAGINA); }} />
          <Opciones
            etiqueta="Alcance"
            valor={alcance}
            onCambio={(v) => { setAlcance(v); setVisibles(POR_PAGINA); }}
            opciones={[{ valor: 'todas', etiqueta: 'Todas' }, { valor: 'personales', etiqueta: 'Personales' }, { valor: 'globales', etiqueta: 'Para todos' }]}
          />
        </Filtros>
      )}
      <section className="pantalla-panel" aria-label="Lista de rutinas">
        {cargando ? <p role="status" className="pantalla-vacio">Cargando rutinas…</p>
          : !datos.rutinas.length ? <p className="pantalla-vacio">No hay rutinas asignadas todavía.</p>
            : !filtradas.length ? <p className="pantalla-vacio">Ninguna rutina coincide con la búsqueda.</p>
              : <Tabla etiqueta="Rutinas asignadas" columnas={columnas} filas={filtradas.slice(0, visibles)} />}
        {filtradas.length > visibles && (
          <div className="mt-4 text-center">
            <Boton onClick={() => setVisibles((v) => v + POR_PAGINA)}>Ver más ({filtradas.length - visibles})</Boton>
          </div>
        )}
      </section>
    </Pantalla>
  );
};

const Avance = ({ valor }) => {
  const porcentaje = Math.round((valor || 0) * 100);
  return (
    <span className="rutina-avance">
      <span aria-hidden="true"><span style={{ width: `${porcentaje}%` }} /></span>
      {porcentaje}%
    </span>
  );
};

export default Rutinas;
