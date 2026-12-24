import { useMemo, useRef, useState } from 'react';
import { Dumbbell, Trash2, UserRound, Users } from 'lucide-react';
import BuscadorSocio from '../../../components/BuscadorSocio';
import MiniaturaEjercicio from '../../../components/MiniaturaEjercicio';
import SelectorEjercicio from '../../../components/SelectorEjercicio';
import { CampoFecha } from '../../../components/SelectorFechaHora';
import { Aviso, Boton, Campo, enfocarPrimerError, ErrorCampo, Formulario, Opciones, Seccion } from '../../../components/pantalla/Pantalla';
import { ETIQUETAS_ROL, textoVisible } from '../../../utils/textos';
import {
  cambiarSugeridos, camposDeTipo, conTipo, copiarDetalle, crearDetalle, DIAS, ETIQUETAS_CAMPO, faltantes, PUBLICOS, revisar, tipoCorresponde,
  tipoSugerido, TIPOS_EJERCICIO, TIPOS_RUTINA,
} from './rutinasFormulario';

/**
 * Armar una rutina: para quién, los ejercicios de cada día y listo. El nombre, el objetivo, las
 * fechas y el entrenador ya vienen puestos y solo se tocan si hace falta.
 */
const EditorRutina = ({ formulario, onCambio, socios, entrenadores, ejercicios, error, guardando, onPortada, onGuardar, onVolver }) => {
  const [dia, setDia] = useState(() => (formulario.detalles.length ? Math.min(...formulario.detalles.map((d) => d.diaSemana)) : 1));
  const [grupo, setGrupo] = useState('');
  const [intento, setIntento] = useState(false);
  const [aviso, setAviso] = useState('');
  const contenido = useRef(null);

  const errores = intento ? revisar(formulario) : {};
  const cambiar = (cambios) => onCambio((actual) => ({ ...actual, ...cambios }));
  const cambiarDetalle = (clave, cambios) => onCambio((actual) => ({
    ...actual, detalles: actual.detalles.map((d) => (d.clave === clave ? { ...d, ...cambios } : d)),
  }));

  const porId = useMemo(() => new Map(ejercicios.map((e) => [String(e.id), e])), [ejercicios]);
  const grupos = useMemo(() => {
    const mapa = new Map(ejercicios.filter((e) => e.grupoMuscular?.id).map((e) => [String(e.grupoMuscular.id), e.grupoMuscular.nombre]));
    return [...mapa].sort((a, b) => a[1].localeCompare(b[1], 'es'));
  }, [ejercicios]);

  const malPuestos = formulario.detalles.filter((d) => !tipoCorresponde(d, porId.get(d.idEjercicio)));
  const cuantos = (valor) => formulario.detalles.filter((d) => d.diaSemana === valor).length;
  const delDia = formulario.detalles.filter((d) => d.diaSemana === dia);
  const diaActual = DIAS.find((d) => d.valor === dia);
  const diasUsados = DIAS.filter((d) => cuantos(d.valor)).length;

  const verDia = (valor) => {
    setDia(valor);
    setAviso('');
  };
  const nombreDe = (detalle) => porId.get(detalle.idEjercicio)?.nombre || detalle.ejercicioNombre;
  const enElDia = (valor) => `en el ${DIAS.find((d) => d.valor === valor).largo.toLowerCase()}`;

  // El mismo ejercicio puede ir en varios días, no dos veces en uno.
  const anadir = (ejercicio) => {
    if (delDia.some((d) => d.idEjercicio === String(ejercicio.id))) {
      setAviso(`${ejercicio.nombre} ya está ${enElDia(dia)}.`);
      return;
    }
    setAviso('');
    onCambio((actual) => ({ ...actual, detalles: [...actual.detalles, crearDetalle(ejercicio, dia)] }));
  };

  const copiarDia = (destino) => {
    const yaEstan = new Set(formulario.detalles.filter((d) => d.diaSemana === destino).map((d) => d.idEjercicio));
    const nuevos = delDia.filter((d) => !yaEstan.has(d.idEjercicio));
    const omitidos = delDia.filter((d) => yaEstan.has(d.idEjercicio)).map(nombreDe);
    onCambio((actual) => ({ ...actual, detalles: [...actual.detalles, ...nuevos.map((d) => copiarDetalle(d, destino))] }));
    setDia(destino);
    setAviso(!omitidos.length ? ''
      : omitidos.length === 1 ? `No se copió ${omitidos[0]}: ya está ${enElDia(destino)}.`
        : `No se copiaron ${new Intl.ListFormat('es').format(omitidos)}: ya están ${enElDia(destino)}.`);
  };

  const enviar = (evento) => {
    evento.preventDefault();
    if (guardando) return;
    setIntento(true);
    const encontrados = revisar(formulario);
    if (!Object.keys(encontrados).length) {
      onGuardar();
      return;
    }
    const incompleto = formulario.detalles.find((d) => faltantes(d).length);
    if (incompleto && !encontrados.idSocio && !encontrados.nombre && !encontrados.objetivo) setDia(incompleto.diaSemana);
    enfocarPrimerError(contenido.current);
  };

  return (
    <Formulario
      titulo="Nueva rutina"
      volver="Volver a rutinas"
      onVolver={onVolver}
      onSubmit={enviar}
      pie={(
        <>
          <p className="pantalla-nota">
            {formulario.detalles.length
              ? `${formulario.detalles.length} ${formulario.detalles.length === 1 ? 'ejercicio' : 'ejercicios'} en ${diasUsados} ${diasUsados === 1 ? 'día' : 'días'}`
              : 'Aún sin ejercicios'}
          </p>
          <Boton type="submit" principal disabled={guardando}>
            {guardando ? 'Asignando…' : formulario.alcance === 'global' ? 'Asignar a todos' : 'Asignar rutina'}
          </Boton>
        </>
      )}
    >
      <div ref={contenido} className="contents">
        {error && <Aviso tipo="error">{error}</Aviso>}

        <Seccion titulo="Para quién">
          <Opciones
            etiqueta="Alcance"
            visible
            valor={formulario.alcance}
            onCambio={(alcance) => cambiar({ alcance })}
            opciones={[
              { valor: 'personal', etiqueta: 'Un socio', icono: UserRound },
              { valor: 'global', etiqueta: 'Todos los socios', icono: Users },
            ]}
          />
          {formulario.alcance === 'personal' ? (
            <div data-error={errores.idSocio ? '' : undefined}>
              <BuscadorSocio
                socios={socios}
                valorId={formulario.idSocio}
                onSeleccionar={(socio) => cambiar({ idSocio: socio ? String(socio.id) : '' })}
                claseEtiqueta="pantalla-etiqueta"
              />
              {errores.idSocio && <ErrorCampo>{errores.idSocio}</ErrorCampo>}
            </div>
          ) : (
            <p className="pantalla-nota self-end">Cada socio activo recibirá su propia copia.</p>
          )}
        </Seccion>

        <Seccion titulo="Tipo de rutina" detalle="El nombre y el objetivo se completan solos. Cámbialos si quieres.">
          <Opciones
            etiqueta="Público"
            visible
            valor={formulario.generoObjetivo}
            onCambio={(generoObjetivo) => onCambio((actual) => cambiarSugeridos(actual, { generoObjetivo }))}
            opciones={Object.entries(PUBLICOS).map(([valor, { etiqueta }]) => ({ valor, etiqueta }))}
          />
          <Campo etiqueta="Tipo" como="select" value={formulario.tipoRutina}
            onChange={(e) => { const tipoRutina = e.target.value; onCambio((actual) => cambiarSugeridos(actual, { tipoRutina })); }}>
            {TIPOS_RUTINA.map((tipo) => <option key={tipo} value={tipo}>{textoVisible(tipo)}</option>)}
          </Campo>
          <Campo etiqueta="Nombre" value={formulario.nombre} error={errores.nombre} onChange={(e) => cambiar({ nombre: e.target.value })} />
          <Campo ancho etiqueta="Objetivo" value={formulario.objetivo} error={errores.objetivo} onChange={(e) => cambiar({ objetivo: e.target.value })} />
        </Seccion>

        <section aria-labelledby="rutina-ejercicios" className="pantalla-panel rutina-ejercicios">
          <div>
            <h3 id="rutina-ejercicios">Ejercicios</h3>
            <p className="pantalla-nota">Elige el día, busca y toca un ejercicio para añadirlo.</p>
          </div>

          <div role="group" aria-label="Día de la semana" className="rutina-dias">
            {DIAS.map(({ valor, corto, largo }) => {
              const total = cuantos(valor);
              return (
                <button key={valor} type="button" aria-pressed={dia === valor} onClick={() => verDia(valor)}
                  aria-label={`${largo}: ${total ? `${total} ${total === 1 ? 'ejercicio' : 'ejercicios'}` : 'sin ejercicios'}`}>
                  <span>{corto}</span>
                  <small>{total || '–'}</small>
                </button>
              );
            })}
          </div>

          <div className="rutina-buscar" data-error={errores.detalles && !formulario.detalles.length ? '' : undefined}>
            <SelectorEjercicio
              etiqueta={`Añadir al ${diaActual.largo.toLowerCase()}`}
              ejercicios={ejercicios}
              grupoMuscularId={grupo}
              onSeleccionar={anadir}
            />
            <Campo etiqueta="Músculo" como="select" value={grupo} onChange={(e) => setGrupo(e.target.value)}>
              <option value="">Todos</option>
              {grupos.map(([id, nombre]) => <option key={id} value={id}>{nombre}</option>)}
            </Campo>
          </div>
          {errores.detalles && <ErrorCampo>{errores.detalles}</ErrorCampo>}
          {aviso && <div role="status" className="rutina-tipo-aviso"><p>{aviso}</p></div>}
          {!ejercicios.length && <Aviso tipo="error">No hay ejercicios en el catálogo, así que todavía no se puede armar una rutina.</Aviso>}

          {malPuestos.map((detalle) => {
            const ejercicio = porId.get(detalle.idEjercicio);
            const sugerido = tipoSugerido(ejercicio);
            const enQueDia = DIAS.find((d) => d.valor === detalle.diaSemana)?.largo.toLowerCase();
            return (
              <div key={detalle.clave} role="status" className="rutina-tipo-aviso">
                <p>{ejercicio.nombre} está como {detalle.tipoEjercicio} ({enQueDia}) y le corresponde {sugerido}.</p>
                <Boton aria-label={`Cambiar ${ejercicio.nombre} a ${sugerido}`} onClick={() => cambiarDetalle(detalle.clave, conTipo(detalle, sugerido))}>
                  Cambiar a {sugerido}
                </Boton>
              </div>
            );
          })}

          {delDia.length > 0 ? (
            <ol className="rutina-lista" aria-label={`Ejercicios del ${diaActual.largo.toLowerCase()}`}>
              {delDia.map((detalle) => (
                <FilaEjercicio
                  key={detalle.clave}
                  detalle={detalle}
                  ejercicio={porId.get(detalle.idEjercicio)}
                  marcar={intento}
                  onCambio={(cambios) => cambiarDetalle(detalle.clave, cambios)}
                  onQuitar={() => onCambio((actual) => ({ ...actual, detalles: actual.detalles.filter((d) => d.clave !== detalle.clave) }))}
                />
              ))}
            </ol>
          ) : (
            <p className="pantalla-vacio">{diaActual.largo} es día de descanso por ahora.</p>
          )}

          {delDia.length > 0 && (
            <div className="rutina-copiar">
              <Campo etiqueta="Copiar este día a" como="select" value="" onChange={(e) => e.target.value && copiarDia(Number(e.target.value))}>
                <option value="">Elige un día</option>
                {DIAS.filter((d) => d.valor !== dia).map((d) => <option key={d.valor} value={d.valor}>{d.largo}</option>)}
              </Campo>
            </div>
          )}
        </section>

        <details className="pantalla-mas" open={Boolean(errores.idEntrenador || errores.fechaFin) || undefined}>
          <summary>Más opciones <span>Entrenador, fechas, foto y notas</span></summary>
          <div className="pantalla-campos">
            <Campo etiqueta="Entrenador" como="select" value={formulario.idEntrenador} error={errores.idEntrenador} onChange={(e) => cambiar({ idEntrenador: e.target.value })}>
              <option value="">Selecciona entrenador</option>
              {entrenadores.map((p) => <option key={p.id} value={p.id}>{p.nombres} {p.apellidos} - {ETIQUETAS_ROL[p.rol]}</option>)}
            </Campo>
            <CampoFecha id="fecha-inicio" etiqueta="Empieza" value={formulario.fechaInicio} onChange={(fechaInicio) => cambiar({ fechaInicio })} />
            <div>
              <CampoFecha id="fecha-final" etiqueta="Termina" value={formulario.fechaFin} min={formulario.fechaInicio} onChange={(fechaFin) => cambiar({ fechaFin })} />
              {errores.fechaFin && <ErrorCampo>{errores.fechaFin}</ErrorCampo>}
            </div>
            <Campo ancho opcional como="textarea" rows={3} etiqueta="Notas para el socio" value={formulario.notas} placeholder="Calentamiento o indicaciones generales" onChange={(e) => cambiar({ notas: e.target.value })} />
            <div className="es-ancho rutina-portada">
              {formulario.imagenUrl ? <img src={formulario.imagenUrl} alt="Portada elegida" /> : <span aria-hidden="true"><Dumbbell size={28} /></span>}
              <div>
                <p className="pantalla-etiqueta">Foto de portada</p>
                <p className="pantalla-nota">El socio la ve en la app.</p>
                <div className="mt-2 flex flex-wrap gap-2">
                  <label className="pantalla-boton rutina-archivo">
                    <input type="file" accept="image/jpeg,image/png,image/webp" aria-label="Subir portada de rutina" onChange={(e) => { onPortada(e.target.files?.[0]); e.target.value = ''; }} />
                    {formulario.imagenUrl ? 'Cambiar foto' : 'Subir foto'}
                  </label>
                  {formulario.imagenUrl && <Boton onClick={() => cambiar({ imagenUrl: '' })}>Quitar</Boton>}
                </div>
              </div>
            </div>
          </div>
        </details>
      </div>
    </Formulario>
  );
};

const FilaEjercicio = ({ detalle, ejercicio, marcar, onCambio, onQuitar }) => {
  const { requeridos, opcionales } = camposDeTipo(detalle.tipoEjercicio);
  const sinLlenar = marcar ? faltantes(detalle) : [];
  const nombre = ejercicio?.nombre || detalle.ejercicioNombre;
  return (
    <li className="rutina-ejercicio">
      <div className="rutina-ejercicio-nombre">
        <MiniaturaEjercicio ejercicio={ejercicio} />
        <div className="min-w-0 flex-1">
          <strong>{nombre}</strong>
          <small>{[ejercicio?.grupoMuscular?.nombre, ejercicio?.equipo].filter(Boolean).join(' · ')}</small>
        </div>
        <Boton className="pantalla-boton--icono" icono={Trash2} aria-label={`Quitar ${nombre}`} onClick={onQuitar} />
      </div>
      <div className="rutina-numeros">
        {[...requeridos, ...opcionales].map((campo) => (
          <Campo
            key={campo}
            etiqueta={ETIQUETAS_CAMPO[campo]}
            type="number"
            inputMode="decimal"
            step="any"
            min={requeridos.includes(campo) ? 1 : 0}
            value={detalle[campo]}
            error={sinLlenar.includes(campo) ? 'Falta' : ''}
            onChange={(e) => onCambio({ [campo]: e.target.value })}
          />
        ))}
      </div>
      <details className="rutina-detalle" open={Boolean(detalle.notas) || undefined}>
        <summary>Tipo de ejercicio y nota</summary>
        <div className="pantalla-campos">
          <Campo etiqueta="Tipo de ejercicio" como="select" value={detalle.tipoEjercicio} onChange={(e) => onCambio({ tipoEjercicio: e.target.value })}>
            {TIPOS_EJERCICIO.map((tipo) => <option key={tipo} value={tipo}>{tipo}</option>)}
          </Campo>
          <Campo etiqueta="Nota" opcional value={detalle.notas} placeholder="Ej. Bajar en 3 segundos" onChange={(e) => onCambio({ notas: e.target.value })} />
        </div>
      </details>
    </li>
  );
};

export default EditorRutina;
