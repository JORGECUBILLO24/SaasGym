import { useEffect, useMemo, useRef, useState } from 'react';
import { Trash2 } from 'lucide-react';
import { Aviso, Boton, Encabezado, Estado, Pantalla } from '../../../components/pantalla/Pantalla';
import { prepararImagen } from '../../../utils/imagen';
import Avatar from '../../../components/Avatar';
import { operacionApi, personalApi } from '../../../services/api';
import { plural } from '../../../utils/textos';
import './perfil.css';

const perfilRecepcionBase = {
  nombre: 'Recepcionista',
  correo: '',
  telefono: '',
  rol: 'Recepcionista',
  gimnasio: '',
  ubicacion: '',
  estado: '',
};

const nombreCompleto = (persona) =>
  [persona.nombres, persona.apellidos].filter(Boolean).join(' ') || persona.email || 'Sin nombre';

const mapearRecepcionista = (persona, gimnasio = '') => ({
  id: persona.id,
  nombre: persona.nombres || '',
  apellido: persona.apellidos || '',
  correo: persona.email || '',
  telefono: persona.telefono || '',
  rol: 'Recepcionista',
  gimnasio: persona.gimnasio || gimnasio,
  ubicacion: persona.sucursal || '',
  estado: persona.activo ? 'Activo' : 'Inactivo',
});

const Perfil = () => {
  const [recepcionistas, setRecepcionistas] = useState([]);
  const [perfilActualApi, setPerfilActualApi] = useState(perfilRecepcionBase);
  const [errorApi, setErrorApi] = useState('');
  const [fotoUrl, setFotoUrl] = useState('');
  const [errorFoto, setErrorFoto] = useState('');
  const [subiendoFoto, setSubiendoFoto] = useState(false);
  const fotoTocadaLocalmente = useRef(false);

  useEffect(() => {
    Promise.allSettled([
      operacionApi.perfil(),
      personalApi.listar(),
    ]).then(([perfil, personal]) => {
      const datosPerfil = perfil.status === 'fulfilled' ? perfil.value : null;
      if (perfil.status === 'fulfilled') {
        const datos = datosPerfil;
        setPerfilActualApi({
          ...perfilRecepcionBase,
          nombre: nombreCompleto(datos),
          correo: datos.email || '',
          telefono: datos.telefono || '',
          rol: datos.rol || 'Recepcionista',
          gimnasio: datos.gimnasio || '',
          ubicacion: datos.sucursal || '',
          estado: datos.activo ? 'Activo' : 'Inactivo',
        });
        if (!fotoTocadaLocalmente.current) {
          setFotoUrl(datos.fotoUrl || '');
        }
      } else {
        setErrorApi('No se pudo cargar el perfil desde la API.');
      }

      if (personal.status === 'fulfilled') {
        setRecepcionistas(
          personal.value
            .filter((persona) => persona.rol === 'ROLE_RECEPCIONISTA')
            .map((persona) => mapearRecepcionista(persona, datosPerfil?.gimnasio || ''))
        );
      }
    });
  }, []);

  const cambiarFoto = async (evento) => {
    const archivo = evento.target.files?.[0];
    evento.target.value = '';
    if (!archivo || subiendoFoto) return;
    setErrorFoto('');
    setSubiendoFoto(true);
    fotoTocadaLocalmente.current = true;
    try {
      const dataUrl = await prepararImagen(archivo, { maxLado: 512, calidad: 0.8, maxBytesEntrada: 5 * 1024 * 1024 });
      await operacionApi.actualizarFoto(dataUrl);
      setFotoUrl(dataUrl);
    } catch (error) {
      setErrorFoto(error.message || 'No se pudo actualizar la foto.');
    } finally {
      setSubiendoFoto(false);
    }
  };

  const quitarFoto = async () => {
    if (subiendoFoto) return;
    setErrorFoto('');
    setSubiendoFoto(true);
    fotoTocadaLocalmente.current = true;
    try {
      await operacionApi.actualizarFoto('');
      setFotoUrl('');
    } catch (error) {
      setErrorFoto(error.message || 'No se pudo quitar la foto.');
    } finally {
      setSubiendoFoto(false);
    }
  };

  const perfilActual = useMemo(() => {
    const recepcionistaActual = recepcionistas.find((persona) => persona.correo === perfilActualApi.correo);
    return recepcionistaActual
      ? {
          ...perfilActualApi,
          nombre: [recepcionistaActual.nombre, recepcionistaActual.apellido].filter(Boolean).join(' '),
          gimnasio: perfilActualApi.gimnasio || recepcionistaActual.gimnasio,
          ubicacion: perfilActualApi.ubicacion || recepcionistaActual.ubicacion,
        }
      : perfilActualApi;
  }, [perfilActualApi, recepcionistas]);

  const recepcionistasVisibles = useMemo(() => {
    const existePerfilActual = recepcionistas.some((persona) => persona.correo === perfilActual.correo);
    if (existePerfilActual || !perfilActual.correo) return recepcionistas;

    return [
      {
        id: 'perfil-actual',
        nombre: perfilActual.nombre,
        apellido: '',
        correo: perfilActual.correo,
        telefono: perfilActual.telefono,
        rol: 'Recepcionista',
        gimnasio: perfilActual.gimnasio,
        ubicacion: perfilActual.ubicacion,
        estado: perfilActual.estado,
      },
      ...recepcionistas,
    ];
  }, [perfilActual, recepcionistas]);
  const activos = recepcionistasVisibles.filter((persona) => persona.estado === 'Activo').length;

  return (
    <Pantalla>
      <Encabezado titulo="Perfil de recepción" detalle="Consulta tu perfil y la lista de recepcionistas asignados a este gimnasio." />
      {errorApi && <Aviso tipo="error">{errorApi}</Aviso>}

      <section className="pantalla-panel perfil-propio" aria-label="Tu perfil">
        <div className="perfil-persona">
          <Avatar fotoUrl={fotoUrl} nombre={perfilActual.nombre} email={perfilActual.correo} tamano={96} respaldo="RC" />
          <div>
            <h3>{perfilActual.nombre}</h3>
            <p className="pantalla-nota">{['Recepcionista', perfilActual.gimnasio].filter(Boolean).join(' · ')}</p>
            <div className="pantalla-acciones">
              <label className="pantalla-boton perfil-foto" aria-disabled={subiendoFoto}>
                {subiendoFoto ? 'Guardando...' : 'Cambiar foto'}
                <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" disabled={subiendoFoto} onChange={cambiarFoto} />
              </label>
              {fotoUrl && <Boton icono={Trash2} onClick={quitarFoto} disabled={subiendoFoto}>Quitar foto</Boton>}
            </div>
          </div>
        </div>
        {errorFoto && <Aviso tipo="error">{errorFoto}</Aviso>}

        <h3>Datos del perfil</h3>
        <dl className="perfil-datos">
          <Dato etiqueta="Nombre completo" valor={perfilActual.nombre} />
          <Dato etiqueta="Correo electrónico" valor={perfilActual.correo} />
          <Dato etiqueta="Teléfono" valor={perfilActual.telefono || 'Sin teléfono'} />
          <Dato etiqueta="Gimnasio asignado" valor={perfilActual.gimnasio} />
          <Dato etiqueta="Ubicación" valor={perfilActual.ubicacion || perfilActual.gimnasio} />
          <Dato etiqueta="Estado" valor={perfilActual.estado || 'Sin dato'} />
        </dl>
      </section>

      <section className="pantalla-panel" aria-labelledby="perfil-equipo">
        <div className="perfil-equipo-titulo">
          <h3 id="perfil-equipo">Equipo de recepcionistas</h3>
          <p className="pantalla-nota">
            <span>{plural(recepcionistasVisibles.length, 'recepcionista', 'recepcionistas')}</span>
            {' · '}
            <span>{plural(activos, 'activo', 'activos')}</span>
          </p>
        </div>
        <div className="perfil-equipo">
          {recepcionistasVisibles.map((recepcionista) => (
            <TarjetaRecepcionista
              key={recepcionista.id || recepcionista.correo}
              recepcionista={recepcionista}
              esActual={recepcionista.correo === perfilActual.correo}
            />
          ))}
        </div>
      </section>
    </Pantalla>
  );
};

const Dato = ({ etiqueta, valor }) => <div><dt>{etiqueta}</dt><dd>{valor}</dd></div>;

const TarjetaRecepcionista = ({ recepcionista, esActual }) => {
  const nombre = [recepcionista.nombre, recepcionista.apellido].filter(Boolean).join(' ') || recepcionista.nombre;

  return (
    <article className={esActual ? 'es-actual' : ''}>
      <Avatar nombre={nombre} email={recepcionista.correo} tamano={44} respaldo="RC" />
      <div>
        <h4>{nombre}</h4>
        {esActual && <p className="perfil-tuyo">Tu perfil</p>}
        <p>{recepcionista.correo || 'Sin correo'}</p>
        <p>{recepcionista.telefono || 'Sin teléfono'}</p>
        {recepcionista.gimnasio && <p>{recepcionista.gimnasio}</p>}
        <Estado>{recepcionista.estado}</Estado>
      </div>
    </article>
  );
};

export default Perfil;
