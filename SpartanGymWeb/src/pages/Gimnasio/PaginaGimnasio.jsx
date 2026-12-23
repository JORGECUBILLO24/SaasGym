import { useEffect } from 'react';
import { Link, Outlet, useParams } from 'react-router-dom';
import { obtenerNombreGimnasio } from '../../utils/configuracionApp';
import { MENSAJE_ACTIVANDO, useDespertarApi } from '../../utils/despertarApi';
import { estiloDeMarca, useMarcaGimnasio } from '../../utils/marcaGimnasio';
import { NOMBRE_PRODUCTO } from '../../utils/marcaProducto';
import CargandoGimnasio from './CargandoGimnasio';

const Aviso = ({ titulo, texto, children }) => (
  <main className="mx-auto flex min-h-dvh max-w-xl flex-col items-start justify-center gap-4 px-5 py-16">
    <h1 className="text-3xl font-black text-white">{titulo}</h1>
    <p className="text-base leading-7 text-gray-300">{texto}</p>
    {children}
  </main>
);

const CLASE_ACCION = 'inline-flex min-h-11 items-center justify-center rounded-lg border border-white/30 px-5 font-bold text-white hover:bg-white/10';

/** /g/:slug y lo que cuelga de ella: trae la marca de ese gimnasio y la entrega a la página. */
const PaginaGimnasio = () => {
  const { slug, estado, configuracion, reintentar } = useMarcaGimnasio(useParams().slug);
  useDespertarApi();

  useEffect(() => {
    if (estado === 'lista') document.title = obtenerNombreGimnasio(configuracion);
    else if (estado === 'no-existe') document.title = `Gimnasio no encontrado · ${NOMBRE_PRODUCTO}`;
  }, [estado, configuracion]);

  if (estado === 'lista') {
    return <div style={estiloDeMarca(configuracion)}><Outlet context={{ slug, configuracion }} /></div>;
  }
  if (estado === 'no-existe') {
    return (
      <Aviso
        titulo="No encontramos ese gimnasio"
        texto={`No hay ningún gimnasio activo con el código «${slug}». Revisa la dirección o pídesela a tu gimnasio.`}
      >
        <Link to="/" className={CLASE_ACCION}>Ir a {NOMBRE_PRODUCTO}</Link>
      </Aviso>
    );
  }
  if (estado === 'no-disponible') {
    return (
      <Aviso titulo="Este gimnasio no está disponible por ahora" texto="Habla con tu gimnasio para saber cuándo vuelve.">
        <Link to="/" className={CLASE_ACCION}>Ir a {NOMBRE_PRODUCTO}</Link>
      </Aviso>
    );
  }
  if (estado === 'error') {
    return (
      <Aviso titulo="No se pudo abrir la página" texto="El servidor no respondió. Prueba de nuevo en un momento.">
        <button type="button" onClick={reintentar} className={CLASE_ACCION}>Reintentar</button>
      </Aviso>
    );
  }
  return <CargandoGimnasio>{estado === 'activando' ? `${MENSAJE_ACTIVANDO}.` : undefined}</CargandoGimnasio>;
};

export default PaginaGimnasio;
