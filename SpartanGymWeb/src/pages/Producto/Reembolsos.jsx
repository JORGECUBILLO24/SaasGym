import { Navigate } from 'react-router-dom';
import TextoFormato from '../../components/TextoFormato';
import { fechaDia } from '../../utils/fechaLocal';
import { useProducto } from '../../utils/useProducto';
import Marco from './Marco';

/** La política que la plataforma escribió y publicó. Sin publicar, la dirección lleva al inicio. */
const Reembolsos = () => {
  const producto = useProducto();
  const { politicaReembolso: politica, estado, reintentar } = producto;
  if (estado === 'listo' && !politica) return <Navigate to="/" replace />;
  return (
    <Marco producto={producto}>
      <article className="pg-ancho pg-legal">
        <h1>Política de reembolso</h1>
        {estado === 'cargando' && <p role="status">Cargando…</p>}
        {estado === 'error' && (
          <>
            <p role="alert">No se pudo cargar. Revisa tu conexión e inténtalo otra vez.</p>
            <p><button type="button" onClick={reintentar} className="pg-boton">Reintentar</button></p>
          </>
        )}
        {politica && (
          <>
            <p className="pg-nota">Vigente desde el {fechaDia(politica.cambiadaEl)}.</p>
            <TextoFormato texto={politica.texto} />
          </>
        )}
      </article>
    </Marco>
  );
};

export default Reembolsos;
