import { useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import CargandoGimnasio from './CargandoGimnasio';
import { gimnasioPublicoApi } from '../../services/api';
import VistaGimnasio from './VistaGimnasio';

const SIN_DATOS = { planes: [], horario: null, sucursales: [], pagina: null };
const SIN_FOTOS = { principal: null, galeria: [] };
const ESPERA_MAXIMA_MS = 6000;

/**
 * Planes, horario, sucursales y el estilo elegido. Se esperan antes de pintar, para no enseñar un estilo
 * y cambiarlo enseguida; si no cargan o tardan demasiado, la página se muestra igual sin ellos.
 */
const useDatosPublicos = (slug) => {
  const [datos, setDatos] = useState(null);
  const [fotos, setFotos] = useState(null);
  useEffect(() => {
    let vigente = true;
    const espera = window.setTimeout(() => setDatos((actual) => actual || SIN_DATOS), ESPERA_MAXIMA_MS);
    gimnasioPublicoApi.obtenerDe(slug)
      .then((recibidos) => {
        if (!vigente) return;
        const completos = { ...SIN_DATOS, ...recibidos };
        setDatos(completos);
        if (!completos.pagina?.conFoto && !completos.pagina?.galeria.length) return;
        gimnasioPublicoApi.fotosDe(slug).catch(() => SIN_FOTOS).then((recibidas) => vigente && setFotos(recibidas));
      })
      .catch(() => vigente && setDatos(SIN_DATOS));
    return () => { vigente = false; window.clearTimeout(espera); };
  }, [slug]);
  return { datos, fotos };
};

/** /g/:slug. PaginaGimnasio trae la marca; lo que el gimnasio no haya puesto, no aparece. */
const PortadaGimnasio = () => {
  const { slug, configuracion } = useOutletContext();
  const { datos, fotos } = useDatosPublicos(slug);
  if (!datos) return <CargandoGimnasio />;
  return <VistaGimnasio slug={slug} configuracion={configuracion} datos={datos} fotos={fotos} />;
};

export default PortadaGimnasio;
