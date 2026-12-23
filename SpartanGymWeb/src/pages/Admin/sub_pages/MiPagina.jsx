import { useCallback, useId, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Check, Copy, ExternalLink, Eye, ImagePlus, Trash2, UploadCloud } from 'lucide-react';
import { AvisoCarga, ErrorCarga } from '../../../components/pantalla/Estados';
import { Aviso, Boton, Campo, Encabezado, ErrorCampo, Pantalla, Seccion } from '../../../components/pantalla/Pantalla';
import { configuracionApi, paginaGimnasioApi } from '../../../services/api';
import { CONFIGURACION_DEFECTO, formatearMoneda, obtenerNombreGimnasio } from '../../../utils/configuracionApp';
import { prepararFoto } from '../../../utils/imagen';
import { estiloDeMarca } from '../../../utils/marcaGimnasio';
import { completarEnlace, DESCRIPCION_DE_SIEMPRE, paginaParaEditar, tituloDeSiempre, vistaPrevia } from '../../../utils/paginaGimnasio';
import { useCarga } from '../../../utils/useCarga';
import { useFocoDialogo } from '../../../utils/useFocoDialogo';
import VistaGimnasio from '../../Gimnasio/VistaGimnasio';
import './miPagina.css';

// Configuración, «Mi página»: lo que cualquiera ve en /g/:slug. Nada cambia ahí hasta publicar.

const MAXIMO_FOTOS = 6;
// Un poco menos de lo que acepta la API (ValidadorPagina).
const FOTO_PRINCIPAL = { maxLado: 1800, maxCaracteres: 880_000 };
const FOTO_GALERIA = { maxLado: 1400, maxCaracteres: 580_000 };

const ESTILOS = [
  { valor: 'DISCO', nombre: 'Disco', detalle: 'Tu nombre en un disco de pesas, sobre tu color.' },
  { valor: 'FOTO', nombre: 'Foto', detalle: 'Tu foto a toda la pantalla y el título en grande.' },
  { valor: 'RECEPCION', nombre: 'Recepción', detalle: 'El horario y la dirección, antes que nada.' },
];

const SECCIONES = [
  { clave: 'planes', nombre: 'Planes', detalle: 'Con su precio. Abajo eliges cuáles.' },
  { clave: 'horario', nombre: 'Horario', detalle: 'El de la semana, y si está abierto ahora.' },
  { clave: 'sucursales', nombre: 'Sucursales', detalle: 'Las direcciones y el enlace al mapa.' },
  { clave: 'galeria', nombre: 'Galería', detalle: 'Las fotos con nombre.' },
  { clave: 'contacto', nombre: 'Contacto', detalle: 'Teléfono, correo, WhatsApp, Facebook e Instagram.' },
];

const MiPagina = () => {
  const [editable, setEditable] = useState(null);
  const [configuracion, setConfiguracion] = useState(null);
  const [pagina, setPagina] = useState(null);
  const [cambiada, setCambiada] = useState(false);
  const [viendo, setViendo] = useState(false);
  const [publicando, setPublicando] = useState(false);
  const [subiendo, setSubiendo] = useState(false);
  const [mensaje, setMensaje] = useState(null);
  const [errorFoto, setErrorFoto] = useState('');
  const [sinNombre, setSinNombre] = useState(false);

  const carga = useCarga(useCallback(async () => {
    const [recibida, marca] = await Promise.all([paginaGimnasioApi.obtener(), configuracionApi.obtenerDelGimnasio()]);
    setEditable(recibida);
    setConfiguracion({ ...CONFIGURACION_DEFECTO, ...marca });
    setPagina(paginaParaEditar(recibida.pagina));
  }, []));

  const cambiar = (cambios) => {
    setPagina((actual) => ({ ...actual, ...(typeof cambios === 'function' ? cambios(actual) : cambios) }));
    setCambiada(true);
    setMensaje(null);
  };

  /** Prepara y coloca una foto; mientras tanto no se puede publicar a medias. */
  const subir = async (archivo, medidas, colocar) => {
    if (!archivo) return;
    setErrorFoto('');
    setSubiendo(true);
    try {
      colocar(await prepararFoto(archivo, medidas));
    } catch (error) {
      setErrorFoto(error.message);
    } finally {
      setSubiendo(false);
    }
  };

  const publicar = async () => {
    if (pagina.galeria.some(({ nombre }) => !nombre.trim())) {
      setViendo(false);
      setSinNombre(true);
      setMensaje({ tipo: 'error', texto: 'Ponle nombre a cada foto de la galería.' });
      return;
    }
    const lista = { ...pagina, facebook: completarEnlace(pagina.facebook), instagram: completarEnlace(pagina.instagram), mapa: completarEnlace(pagina.mapa) };
    setPublicando(true);
    setMensaje(null);
    try {
      await paginaGimnasioApi.publicar(lista);
      setPagina(lista);
      setCambiada(false);
      setSinNombre(false);
      setMensaje({ tipo: 'exito', texto: 'Página publicada. Ya la puede ver cualquiera.' });
    } catch (error) {
      setMensaje({ tipo: 'error', texto: error?.status ? error.message : 'No se pudo publicar. Revisa tu conexión e inténtalo de nuevo.' });
    } finally {
      setPublicando(false);
      setViendo(false);
    }
  };

  if (carga.estado !== 'listo') {
    return (
      <Pantalla>
        <Encabezado titulo="Mi página" detalle="Lo que cualquiera ve de tu gimnasio en internet." />
        <section className="pantalla-panel" aria-label="Mi página" aria-busy={carga.estado === 'cargando'}>
          {carga.estado === 'cargando'
            ? <><AvisoCarga>Cargando tu página…</AvisoCarga><p aria-hidden="true" className="pantalla-nota">Cargando tu página…</p></>
            : <ErrorCarga titulo="No se pudo cargar tu página" detalle={carga.detalle} onReintentar={carga.reintentar} />}
        </section>
      </Pantalla>
    );
  }

  const nombre = obtenerNombreGimnasio(configuracion);
  const alternarPlan = (id) => cambiar(({ planesOcultos }) => ({
    planesOcultos: planesOcultos.includes(id) ? planesOcultos.filter((otro) => otro !== id) : [...planesOcultos, id],
  }));
  const texto = (clave) => ({ value: pagina[clave], onChange: (evento) => cambiar({ [clave]: evento.target.value }) });

  return (
    <Pantalla>
      <Encabezado titulo="Mi página" detalle="Lo que cualquiera ve de tu gimnasio en internet. Los cambios salen cuando los publicas." />
      <EnlacePagina slug={editable.slug} />

      <Seccion titulo="Estilo" detalle="Los tres usan el color de tu gimnasio.">
        <div role="radiogroup" aria-label="Estilo de la página" className="mipagina-estilos es-ancho">
          {ESTILOS.map(({ valor, nombre: nombreEstilo, detalle }) => (
            <label key={valor}>
              <input type="radio" name="estilo" value={valor} checked={pagina.estilo === valor} onChange={() => cambiar({ estilo: valor })} />
              <Croquis estilo={valor} />
              <strong>{nombreEstilo}</strong>
              <small>{detalle}</small>
            </label>
          ))}
        </div>
      </Seccion>

      <Seccion titulo="Textos" detalle="Si los dejas vacíos, quedan los de siempre.">
        <Campo etiqueta="Título" opcional ancho maxLength={80} placeholder={tituloDeSiempre(nombre)} {...texto('titulo')} />
        <Campo etiqueta="Descripción" opcional ancho como="textarea" rows={3} maxLength={300} placeholder={DESCRIPCION_DE_SIEMPRE}
          ayuda={`${pagina.descripcion.length} de 300 caracteres.`} {...texto('descripcion')} />
      </Seccion>

      <Seccion titulo="Fotos" detalle="PNG, JPG o WEBP de hasta 12 MB. Se reducen solas al subirlas. Usa fotos tuyas o que tengas permiso de usar.">
        <div className="mipagina-principal es-ancho">
          <span className="pantalla-etiqueta">Foto principal</span>
          {pagina.fotoPrincipal && <img src={pagina.fotoPrincipal} alt="Tu foto principal" />}
          <div className="pantalla-acciones">
            <SubirFoto icono={UploadCloud} deshabilitado={subiendo}
              onArchivo={(archivo) => subir(archivo, FOTO_PRINCIPAL, (fotoPrincipal) => cambiar({ fotoPrincipal }))}>
              {pagina.fotoPrincipal ? 'Cambiar foto principal' : 'Subir foto principal'}
            </SubirFoto>
            {pagina.fotoPrincipal && <Boton icono={Trash2} onClick={() => cambiar({ fotoPrincipal: null })}>Quitar foto principal</Boton>}
          </div>
          <p className="pantalla-ayuda">
            {pagina.estilo === 'RECEPCION'
              ? 'El estilo Recepción no usa la foto principal; se guarda por si cambias de estilo.'
              : pagina.fotoPrincipal ? 'Va al inicio de la página.'
                : configuracion.fondoLogin ? 'Sin ella se usa el fondo de acceso de tu gimnasio.'
                  : pagina.estilo === 'FOTO' ? 'Sin ella se usa una foto nuestra.' : 'Sin ella se dibuja el disco con tu nombre.'}
          </p>
        </div>
        <Galeria fotos={pagina.galeria} sinNombre={sinNombre} subiendo={subiendo} onSubir={subir} onCambio={(galeria) => cambiar(typeof galeria === 'function' ? (actual) => ({ galeria: galeria(actual.galeria) }) : { galeria })} />
        <div role="status" className="es-ancho mipagina-estado">{subiendo && <p className="pantalla-nota">Preparando la foto…</p>}</div>
        {errorFoto && <div role="alert" className="es-ancho"><ErrorCampo>{errorFoto}</ErrorCampo></div>}
      </Seccion>

      <Seccion titulo="Contacto y redes" detalle="El teléfono y el correo salen de «Gimnasio y marca».">
        <div className="es-ancho mipagina-dos">
          <Campo etiqueta="WhatsApp" opcional type="tel" autoComplete="off" placeholder="8888 1111" {...texto('whatsapp')} />
          <Campo etiqueta="Enlace al mapa" opcional type="url" autoComplete="off" placeholder="https://maps.app.goo.gl/…" ayuda="En Google Maps: Compartir, Copiar vínculo." {...texto('mapa')} />
          <Campo etiqueta="Facebook" opcional type="url" autoComplete="off" placeholder="https://facebook.com/tugimnasio" {...texto('facebook')} />
          <Campo etiqueta="Instagram" opcional type="url" autoComplete="off" placeholder="https://instagram.com/tugimnasio" {...texto('instagram')} />
        </div>
      </Seccion>

      <Seccion titulo="Qué se muestra" detalle="Lo que no tenga datos no aparece, aunque esté marcado.">
        <div className="mipagina-casillas es-ancho">
          {SECCIONES.map(({ clave, nombre: seccion, detalle }) => (
            <label key={clave} className="pantalla-casilla">
              <input type="checkbox" checked={pagina.mostrar[clave]} onChange={() => cambiar(({ mostrar }) => ({ mostrar: { ...mostrar, [clave]: !mostrar[clave] } }))} />
              <span>{seccion}<small>{detalle}</small></span>
            </label>
          ))}
        </div>
        {pagina.mostrar.planes && editable.planes.length > 0 && (
          <fieldset className="es-ancho">
            <legend className="pantalla-etiqueta">Planes que se muestran</legend>
            <div className="mipagina-casillas">
              {editable.planes.map(({ id, nombre: plan, precio }) => (
                <label key={id} className="pantalla-casilla">
                  <input type="checkbox" checked={!pagina.planesOcultos.includes(id)} onChange={() => alternarPlan(id)} />
                  <span>{plan}<small>{formatearMoneda(precio, configuracion.currency)}</small></span>
                </label>
              ))}
            </div>
          </fieldset>
        )}
      </Seccion>

      <div className="pantalla-pie">
        {mensaje ? <Aviso tipo={mensaje.tipo}>{mensaje.texto}</Aviso> : <p className="pantalla-nota">{cambiada ? 'Tienes cambios sin publicar.' : editable.pagina ? 'Todo está publicado.' : 'Todavía no la has editado: se ve la página de siempre.'}</p>}
        <Boton icono={Eye} disabled={subiendo} onClick={() => setViendo(true)}>Vista previa</Boton>
        <Boton principal disabled={subiendo || publicando || !cambiada} onClick={publicar}>{publicando ? 'Publicando…' : 'Publicar'}</Boton>
      </div>

      {viendo && (
        <VistaPrevia configuracion={configuracion} slug={editable.slug} {...vistaPrevia(editable, pagina)}
          publicando={publicando} puedePublicar={cambiada} onPublicar={publicar} onCerrar={() => setViendo(false)} />
      )}
    </Pantalla>
  );
};

const EnlacePagina = ({ slug }) => {
  const campo = useRef(null);
  const [copia, setCopia] = useState('');
  const enlace = `${window.location.origin}/g/${slug}`;
  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(enlace);
      setCopia('Enlace copiado.');
    } catch {
      // Sin permiso o sin https no hay portapapeles: queda seleccionado para copiarlo a mano.
      campo.current?.select();
      setCopia('Cópialo tú: ya está seleccionado.');
    }
  };
  return (
    <section className="pantalla-panel mipagina-enlace" aria-label="Enlace de tu página">
      <div className="pantalla-campo"><input ref={campo} readOnly aria-label="Enlace de tu página" value={enlace} onFocus={(evento) => evento.target.select()} /></div>
      <Boton icono={copia.startsWith('Enlace') ? Check : Copy} onClick={copiar}>Copiar enlace</Boton>
      <a className="pantalla-boton" href={`/g/${slug}`} target="_blank" rel="noreferrer"><ExternalLink size={18} aria-hidden="true" />Ver publicada</a>
      <p role="status" className="pantalla-nota">{copia}</p>
    </section>
  );
};

const SubirFoto = ({ icono: Icono, deshabilitado, onArchivo, children }) => (
  <label className="pantalla-boton mipagina-subir" data-deshabilitado={deshabilitado ? '' : undefined}>
    <Icono size={18} aria-hidden="true" />{children}
    <input type="file" className="sr-only" accept="image/png,image/jpeg,image/webp" disabled={deshabilitado}
      onChange={(evento) => { onArchivo(evento.currentTarget.files?.[0]); evento.currentTarget.value = ''; }} />
  </label>
);

const Galeria = ({ fotos, sinNombre, subiendo, onSubir, onCambio }) => {
  const id = useId();
  const editar = (indice, cambios) => onCambio((lista) => lista.map((foto, i) => (i === indice ? { ...foto, ...cambios } : foto)));
  return (
    <div role="group" aria-labelledby={id} className="es-ancho">
      <span id={id} className="pantalla-etiqueta">Galería ({fotos.length} de {MAXIMO_FOTOS})</span>
      {fotos.length > 0 && (
        <ul className="mipagina-galeria">
          {fotos.map(({ nombre, imagen }, indice) => (
            <li key={indice}>
              <img src={imagen} alt="" />
              <Campo etiqueta={`Nombre de la foto ${indice + 1}`} maxLength={40} placeholder="Área de pesas" value={nombre}
                error={sinNombre && !nombre.trim() ? 'Escribe su nombre.' : ''} onChange={(evento) => editar(indice, { nombre: evento.target.value })} />
              <Boton className="pantalla-boton--icono" icono={Trash2} aria-label={`Quitar la foto ${indice + 1}`} onClick={() => onCambio((lista) => lista.filter((_, i) => i !== indice))} />
            </li>
          ))}
        </ul>
      )}
      {fotos.length < MAXIMO_FOTOS && (
        <SubirFoto icono={ImagePlus} deshabilitado={subiendo}
          onArchivo={(archivo) => onSubir(archivo, FOTO_GALERIA, (imagen) => onCambio((lista) => [...lista, { nombre: '', imagen }]))}>
          Agregar foto
        </SubirFoto>
      )}
    </div>
  );
};

/** Dibujo de cada estilo, con el color del gimnasio. */
const Croquis = ({ estilo }) => (
  <svg viewBox="0 0 160 100" aria-hidden="true" className="mipagina-croquis">
    {estilo === 'DISCO' && (
      <>
        <rect className="es-color" y="14" width="160" height="60" />
        <circle className="es-negro" cx="122" cy="46" r="30" /><circle className="es-aro" cx="122" cy="46" r="21" /><circle className="es-claro" cx="122" cy="46" r="5" />
        <path className="es-sobre" d="M10 32h54v9H10zM10 45h40v9H10z" /><path className="es-gris" d="M10 82h42v10H10zM59 82h42v10H59zM108 82h42v10h-42z" />
      </>
    )}
    {estilo === 'FOTO' && (
      <>
        <rect className="es-negro" width="160" height="72" /><path className="es-sombra" d="M70 72 112 18l48 54z" />
        <path className="es-claro" d="M10 26h70v12H10zM10 42h50v12H10z" /><path className="es-color" d="M10 60h140v2H10zM0 72h160v8H0z" /><path className="es-gris" d="M10 87h140v2H10zM10 95h140v2H10z" />
      </>
    )}
    {estilo === 'RECEPCION' && (
      <>
        <path className="es-tinta" d="M10 24h56v8H10zM10 36h42v8H10z" /><path className="es-color" d="M10 54h28v9H10z" />
        <rect className="es-color" x="84" y="12" width="66" height="60" rx="4" /><path className="es-sobre" d="M91 20h40v4H91zM91 32h52v3H91zM91 41h52v3H91zM91 50h52v3H91zM91 59h52v3H91z" />
        <path className="es-gris" d="M10 84h140v2H10zM10 94h140v2H10z" />
      </>
    )}
  </svg>
);

/** La página como quedará, a pantalla completa. Los enlaces no llevan a ningún lado. */
const VistaPrevia = ({ configuracion, slug, datos, fotos, publicando, puedePublicar, onPublicar, onCerrar }) => {
  const dialogoRef = useFocoDialogo(() => { if (!publicando) onCerrar(); });
  const quedarse = (evento) => { if (evento.target.closest('a')) evento.preventDefault(); };
  return createPortal(
    <div ref={dialogoRef} role="dialog" aria-modal="true" aria-label="Vista previa de tu página" className="mipagina-previa">
      <div className="pantalla mipagina-previa-barra">
        <p><strong>Vista previa</strong> <span>{puedePublicar ? 'Todavía no la ve nadie.' : 'Es la que está publicada.'}</span></p>
        <Boton data-foco-inicial="" disabled={publicando} onClick={onCerrar}>Seguir editando</Boton>
        <Boton principal disabled={publicando || !puedePublicar} onClick={onPublicar}>{publicando ? 'Publicando…' : 'Publicar'}</Boton>
      </div>
      <div className="mipagina-previa-pagina" style={estiloDeMarca(configuracion)} onClickCapture={quedarse}>
        <VistaGimnasio slug={slug} configuracion={configuracion} datos={datos} fotos={fotos} />
      </div>
    </div>,
    document.body,
  );
};

export default MiPagina;
