import { useCallback, useEffect, useState } from 'react';
import { History } from 'lucide-react';
import { Lista } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Buscar, Encabezado, Filtros, Pantalla } from '../../../components/pantalla/Pantalla';
import { historialApi } from '../../../services/api';
import { ETIQUETAS_ROL } from '../../../utils/textos';
import { fechaYHora } from '../../../utils/fechaLocal';
import { useCarga } from '../../../utils/useCarga';
import './historial.css';

const SIN_FILTROS = { texto: '', desde: '', hasta: '' };

/** Quién cambió qué y cuándo, lo más reciente primero. No se puede editar ni borrar. */
const Historial = () => {
  const [filtros, setFiltros] = useState(SIN_FILTROS);
  // Lo que ya se pidió: se espera a que deje de escribir para no pedir en cada letra.
  const [pedidos, setPedidos] = useState(SIN_FILTROS);
  const [pagina, setPagina] = useState({ registros: [], hayMas: false });
  const [error, setError] = useState('');
  const [trayendo, setTrayendo] = useState(false);

  useEffect(() => {
    const espera = window.setTimeout(() => setPedidos(filtros), 300);
    return () => window.clearTimeout(espera);
  }, [filtros]);

  const cargar = useCallback(async () => { setError(''); setPagina(await historialApi.buscar(pedidos)); }, [pedidos]);
  const carga = useCarga(cargar);
  const poner = (campo) => (valor) => setFiltros((actual) => ({ ...actual, [campo]: valor }));
  const filtrado = Object.values(pedidos).some(Boolean);

  const verMas = async () => {
    if (trayendo) return;
    setTrayendo(true);
    setError('');
    try {
      const mas = await historialApi.buscar({ ...pedidos, antesDe: pagina.registros.at(-1).id });
      setPagina((actual) => ({ registros: [...actual.registros, ...mas.registros], hayMas: mas.hayMas }));
    } catch (fallo) {
      setError(fallo.message || 'No se pudo traer más.');
    } finally {
      setTrayendo(false);
    }
  };

  return (
    <Pantalla>
      <Encabezado titulo="Historial" detalle="Lo que cambió el personal. Las entradas y las reservas de clases tienen su propia lista." />
      <Filtros>
        <Buscar etiqueta="Buscar por correo, acción o nombre" valor={filtros.texto} onCambio={poner('texto')} />
        <label className="historial-fecha">Desde <input type="date" value={filtros.desde} max={filtros.hasta || undefined} onChange={(e) => poner('desde')(e.target.value)} /></label>
        <label className="historial-fecha">Hasta <input type="date" value={filtros.hasta} min={filtros.desde || undefined} onChange={(e) => poner('hasta')(e.target.value)} /></label>
      </Filtros>
      <Lista
        carga={carga}
        nombre="cambios"
        etiqueta="Historial de cambios"
        columnas={[
          { id: 'que', titulo: 'Qué hizo', principal: true, ancho: '32%', celda: (r) => <><strong>{r.accion}</strong>{r.sobre && <small>{r.sobre}</small>}</> },
          { id: 'cambios', titulo: 'Cambios', ancho: '30%', celda: (r) => <Cambios cambios={r.cambios} /> },
          { id: 'quien', titulo: 'Quién', celda: (r) => <>{r.quien}<small>{ETIQUETAS_ROL[r.rol]}</small></> },
          { id: 'fecha', titulo: 'Cuándo', celda: (r) => fechaYHora(r.fecha) },
        ]}
        filas={pagina.registros}
        total={filtrado ? 1 : pagina.registros.length}
        vacio={{ icono: History, titulo: 'Todavía no hay cambios', detalle: 'Desde ahora, cada cobro, precio o dato que cambie el personal queda aquí con su nombre.' }}
        onQuitarFiltros={() => { setFiltros(SIN_FILTROS); setPedidos(SIN_FILTROS); }}
      >
        {error && <Aviso tipo="error">{error}</Aviso>}
        {pagina.hayMas && <div className="historial-mas"><Boton aria-disabled={trayendo} onClick={verMas}>{trayendo ? 'Cargando…' : 'Ver más antiguos'}</Boton></div>}
      </Lista>
    </Pantalla>
  );
};

// La configuración se guarda por claves: aquí se dicen como en su pantalla.
const CAMPOS = {
  gymName: 'Nombre del gimnasio', email: 'Correo', phone: 'Teléfono', currency: 'Moneda', taxRate: 'Impuesto (%)', theme: 'Tema',
  themeSource: 'Origen del tema', accentColor: 'Color', appName: 'Nombre en la app', appLogo: 'Logo', logoPrincipal: 'Logo principal',
  logoAcceso: 'Logo de acceso', fondoLogin: 'Fondo de acceso',
};

const Cambios = ({ cambios }) => (cambios.length ? (
  <ul className="historial-cambios">
    {cambios.map((cambio, i) => (
      <li key={`${cambio.campo}-${i}`}>
        <span>{CAMPOS[cambio.campo] || cambio.campo}:</span> {cambio.antes == null ? <span>vacío</span> : <del>{cambio.antes}</del>} <span aria-hidden="true">→</span><span className="sr-only"> ahora </span> <ins>{cambio.despues ?? 'vacío'}</ins>
      </li>
    ))}
  </ul>
) : '—');

export default Historial;
