import { useCallback, useState } from 'react';
import { ClipboardList } from 'lucide-react';
import { Lista } from '../../../components/pantalla/Estados';
import { Buscar, Encabezado, Filtros, Opciones, Pantalla } from '../../../components/pantalla/Pantalla';
import { operacionApi } from '../../../services/api';
import { claseEstado, textoVisible } from '../../../utils/textos';
import { useCarga } from '../../../utils/useCarga';

const opcionesFiltro = ['Todos', 'Permitido', 'Denegado'].map((valor) => ({ valor, etiqueta: valor }));

// Igual que la API: un registro viejo sin estado cuenta como permitido y cualquier otro motivo no dejó entrar.
const entradaPermitida = (estado) => estado == null || estado === 'Permitido';

const COLUMNAS = [
  { id: 'socio', titulo: 'Socio', principal: true, ancho: '45%', celda: (asistencia) => <strong>{asistencia.socio}</strong> },
  {
    id: 'hora',
    titulo: 'Hora de entrada',
    celda: (asistencia) => (asistencia.fechaHora ? new Date(asistencia.fechaHora).toLocaleString('es-NI') : 'N/A'),
  },
  {
    id: 'estado',
    titulo: 'Estado',
    silueta: 'etiqueta',
    celda: (asistencia) => (
      <span className={`pantalla-estado ${claseEstado(asistencia.estado ?? 'Permitido')}`}>
        {textoVisible(asistencia.estado ?? 'Permitido') || 'Denegado'}
      </span>
    ),
  },
];

const Asistencias = () => {
  const [busqueda, setBusqueda] = useState('');
  const [filtroEstado, setFiltroEstado] = useState('Todos');
  const [listaAsistencias, setListaAsistencias] = useState([]);
  const cargar = useCallback(async () => setListaAsistencias(await operacionApi.asistenciasRecientes()), []);
  const carga = useCarga(cargar);

  const fechaActual = new Intl.DateTimeFormat('es-NI', {
    weekday: 'long',
    day: '2-digit',
    month: 'short',
  }).format(new Date());

  const asistenciasFiltradas = listaAsistencias.filter((asistencia) => {
    const nombreSocio = asistencia.socio || '';
    const resultado = entradaPermitida(asistencia.estado) ? 'Permitido' : 'Denegado';
    const coincideBusqueda = nombreSocio.toLowerCase().includes(busqueda.toLowerCase().trim());
    const coincideEstado = filtroEstado === 'Todos' || resultado === filtroEstado;
    return coincideBusqueda && coincideEstado;
  });

  return (
    <Pantalla>
      <Encabezado titulo="Control de asistencias" detalle={`Gestiona el flujo diario de los socios · ${fechaActual}`} />
      <Filtros>
        <Buscar etiqueta="Buscar socio" valor={busqueda} onCambio={setBusqueda} />
        <Opciones etiqueta="Resultado de la entrada" opciones={opcionesFiltro} valor={filtroEstado} onCambio={setFiltroEstado} />
      </Filtros>
      <Lista
        carga={carga}
        nombre="asistencias"
        etiqueta="Asistencias"
        columnas={COLUMNAS}
        filas={asistenciasFiltradas}
        total={listaAsistencias.length}
        vacio={{ icono: ClipboardList, titulo: 'Todavía no hay asistencias', detalle: 'Aquí se ven las entradas al registrarlas en Check-in.' }}
        onQuitarFiltros={() => { setBusqueda(''); setFiltroEstado('Todos'); }}
      />
    </Pantalla>
  );
};

export default Asistencias;
