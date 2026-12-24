// Datos del formulario de rutinas: valores iniciales, revisión y lo que se envía a la API.
import { textoVisible } from '../../../utils/textos';

export const TIPOS_RUTINA = ['Hipertrofia', 'Fuerza', 'Definicion', 'Resistencia', 'Salud'];
export const TIPOS_EJERCICIO = ['Fuerza', 'Cardio', 'Movilidad', 'Funcional', 'Estiramiento'];

export const DIAS = [
  { valor: 1, corto: 'Lun', largo: 'Lunes' },
  { valor: 2, corto: 'Mar', largo: 'Martes' },
  { valor: 3, corto: 'Mié', largo: 'Miércoles' },
  { valor: 4, corto: 'Jue', largo: 'Jueves' },
  { valor: 5, corto: 'Vie', largo: 'Viernes' },
  { valor: 6, corto: 'Sáb', largo: 'Sábado' },
  { valor: 7, corto: 'Dom', largo: 'Domingo' },
];

export const PUBLICOS = {
  Todos: { etiqueta: 'Mixta', nombre: 'Rutina mixta', objetivo: 'Plan equilibrado adaptable para cualquier socio.' },
  Hombres: { etiqueta: 'Hombre', nombre: 'Rutina hombre', objetivo: 'Hipertrofia, fuerza progresiva y control técnico.' },
  Mujeres: { etiqueta: 'Mujer', nombre: 'Rutina mujer', objetivo: 'Tonificación, glúteos, fuerza funcional y resistencia.' },
};

// Los requeridos deben tener valor para guardar; los opcionales se envían solo si se llenan.
const CAMPOS_POR_TIPO = {
  Fuerza: { requeridos: ['series', 'repeticiones'], opcionales: ['pesoSugeridoKg', 'tiempoDescansoSegundos'] },
  Cardio: { requeridos: ['duracionSegundos'], opcionales: ['velocidadNivel', 'inclinacion', 'distanciaMetros', 'tiempoDescansoSegundos'] },
  Movilidad: { requeridos: ['duracionSegundos'], opcionales: ['repeticiones'] },
  Estiramiento: { requeridos: ['duracionSegundos'], opcionales: ['repeticiones'] },
  Funcional: { requeridos: ['series', 'repeticiones'], opcionales: ['duracionSegundos', 'tiempoDescansoSegundos'] },
};

export const ETIQUETAS_CAMPO = {
  series: 'Series',
  repeticiones: 'Reps',
  pesoSugeridoKg: 'Peso (kg)',
  tiempoDescansoSegundos: 'Descanso (s)',
  velocidadNivel: 'Velocidad',
  inclinacion: 'Inclinación (%)',
  duracionSegundos: 'Duración (s)',
  distanciaMetros: 'Distancia (m)',
};

export const camposDeTipo = (tipo) => CAMPOS_POR_TIPO[tipo] || CAMPOS_POR_TIPO.Fuerza;

const CAMPOS_NUMERICOS = Object.keys(ETIQUETAS_CAMPO);

const fechaIso = (dias = 0) => {
  const fecha = new Date();
  fecha.setDate(fecha.getDate() + dias);
  fecha.setMinutes(fecha.getMinutes() - fecha.getTimezoneOffset());
  return fecha.toISOString().slice(0, 10);
};

let siguienteClave = 0;
const claveNueva = () => { siguienteClave += 1; return siguienteClave; };

// El tipo de cada ejercicio sale de su categoría en la biblioteca.
const TIPO_POR_CATEGORIA = { Cardio: 'Cardio', Movilidad: 'Movilidad', Estiramiento: 'Estiramiento', 'Pliometría': 'Funcional' };

// Tipos que tienen sentido para cada uno: con otro, se avisa.
const TIPOS_COMPATIBLES = {
  Fuerza: ['Fuerza', 'Funcional'],
  Funcional: ['Funcional', 'Fuerza', 'Cardio'],
  Cardio: ['Cardio', 'Funcional'],
  Movilidad: ['Movilidad', 'Estiramiento'],
  Estiramiento: ['Estiramiento', 'Movilidad'],
};

const DURACION_INICIAL = { Cardio: 600, Movilidad: 30, Estiramiento: 30 };
const VALORES_INICIALES = { series: 3, repeticiones: 12 };

/** Los ejercicios antiguos no tienen categoría: de ellos solo se sabe si son de cardio por su grupo. */
export const tipoSugerido = (ejercicio) => TIPO_POR_CATEGORIA[ejercicio?.categoria]
  || (!ejercicio?.categoria && ejercicio?.grupoMuscular?.nombre === 'Cardio' ? 'Cardio' : 'Fuerza');

export const tipoCorresponde = (detalle, ejercicio) => !ejercicio
  || TIPOS_COMPATIBLES[tipoSugerido(ejercicio)].includes(detalle.tipoEjercicio);

/** El ejercicio pasado a otro tipo, con lo que ese tipo pide ya puesto. */
export const conTipo = (detalle, tipo) => ({
  ...detalle,
  ...Object.fromEntries(camposDeTipo(tipo).requeridos
    .filter((campo) => detalle[campo] === '' || detalle[campo] == null)
    .map((campo) => [campo, campo === 'duracionSegundos' ? DURACION_INICIAL[tipo] : VALORES_INICIALES[campo]])),
  tipoEjercicio: tipo,
});

/** Un ejercicio recién elegido, listo para guardar: en fuerza, 3 series de 12 con un minuto de descanso. */
export const crearDetalle = (ejercicio, diaSemana) => {
  const tipo = tipoSugerido(ejercicio);
  return conTipo({
    clave: claveNueva(),
    idEjercicio: String(ejercicio.id),
    ejercicioNombre: ejercicio.nombre || '',
    diaSemana,
    series: '',
    repeticiones: '',
    pesoSugeridoKg: '',
    tiempoDescansoSegundos: camposDeTipo(tipo).requeridos.includes('series') ? 60 : '',
    velocidadNivel: '',
    inclinacion: '',
    duracionSegundos: '',
    distanciaMetros: '',
    notas: '',
  }, tipo);
};

export const copiarDetalle = (detalle, diaSemana) => ({ ...detalle, clave: claveNueva(), diaSemana });

export const nombreSugerido = (publico, tipoRutina) => `${PUBLICOS[publico]?.nombre || 'Rutina'} - ${textoVisible(tipoRutina)}`;

export const crearFormulario = (idEntrenador = '') => ({
  alcance: 'personal',
  idSocio: '',
  idEntrenador,
  nombre: nombreSugerido('Todos', 'Hipertrofia'),
  imagenUrl: '',
  generoObjetivo: 'Todos',
  tipoRutina: 'Hipertrofia',
  fechaInicio: fechaIso(),
  fechaFin: fechaIso(28),
  objetivo: PUBLICOS.Todos.objetivo,
  notas: '',
  detalles: [],
});

/** Una rutina ya asignada como punto de partida: solo falta elegir para quién es. */
export const crearDesdeRutina = (rutina, idEntrenador) => ({
  ...crearFormulario(idEntrenador),
  nombre: rutina.nombre || '',
  imagenUrl: rutina.imagenUrl || '',
  generoObjetivo: PUBLICOS[rutina.generoObjetivo] ? rutina.generoObjetivo : 'Todos',
  tipoRutina: TIPOS_RUTINA.includes(rutina.tipoRutina) ? rutina.tipoRutina : 'Hipertrofia',
  objetivo: rutina.objetivo || '',
  notas: rutina.notas || '',
  detalles: (rutina.ejercicios || []).map((e) => ({
    clave: claveNueva(),
    idEjercicio: String(e.ejercicioId),
    ejercicioNombre: e.ejercicio || '',
    tipoEjercicio: CAMPOS_POR_TIPO[e.tipoEjercicio] ? e.tipoEjercicio : 'Fuerza',
    diaSemana: e.diaSemana || 1,
    ...Object.fromEntries(CAMPOS_NUMERICOS.map((campo) => [campo, e[campo] ?? ''])),
    notas: e.notas || '',
  })),
});

/** Al cambiar el público o el tipo, el nombre y el objetivo sugeridos se ajustan si nadie los escribió. */
export const cambiarSugeridos = (formulario, cambios) => {
  const nuevo = { ...formulario, ...cambios };
  if (formulario.nombre === nombreSugerido(formulario.generoObjetivo, formulario.tipoRutina)) {
    nuevo.nombre = nombreSugerido(nuevo.generoObjetivo, nuevo.tipoRutina);
  }
  if (formulario.objetivo === PUBLICOS[formulario.generoObjetivo]?.objetivo) {
    nuevo.objetivo = PUBLICOS[nuevo.generoObjetivo]?.objetivo;
  }
  return nuevo;
};

const vacio = (valor) => valor === '' || valor == null;

/** Números que le faltan a un ejercicio, según su tipo. */
export const faltantes = (detalle) => camposDeTipo(detalle.tipoEjercicio).requeridos
  .filter((campo) => vacio(detalle[campo]) || Number(detalle[campo]) < 1);

export const revisar = (formulario) => {
  const errores = {};
  if (formulario.alcance === 'personal' && !formulario.idSocio) errores.idSocio = 'Elige al socio que hará la rutina.';
  if (!formulario.nombre.trim()) errores.nombre = 'Escribe un nombre para la rutina.';
  if (!formulario.objetivo.trim()) errores.objetivo = 'Escribe el objetivo.';
  if (!formulario.idEntrenador) errores.idEntrenador = 'Elige un entrenador.';
  if (formulario.fechaInicio && formulario.fechaFin && formulario.fechaFin < formulario.fechaInicio) {
    errores.fechaFin = 'La fecha final no puede ser anterior a la de inicio.';
  }
  if (!formulario.detalles.length) errores.detalles = 'Añade al menos un ejercicio.';
  else if (formulario.detalles.some((detalle) => faltantes(detalle).length)) errores.detalles = 'Hay ejercicios con datos sin llenar.';
  return errores;
};

export const construirPayload = (formulario) => ({
  idSocio: formulario.alcance === 'global' ? null : formulario.idSocio,
  idEntrenador: formulario.idEntrenador,
  esGlobal: formulario.alcance === 'global',
  nombre: formulario.nombre.trim(),
  imagenUrl: formulario.imagenUrl || null,
  tipoRutina: formulario.tipoRutina,
  generoObjetivo: formulario.generoObjetivo,
  fechaInicio: formulario.fechaInicio || null,
  fechaFin: formulario.fechaFin || null,
  objetivo: formulario.objetivo.trim(),
  notas: formulario.notas.trim() || null,
  // Por día y, dentro de cada día, en el orden en que se añadieron.
  detalles: [...formulario.detalles].sort((a, b) => a.diaSemana - b.diaSemana).map((detalle, indice) => {
    const { requeridos, opcionales } = camposDeTipo(detalle.tipoEjercicio);
    const activos = [...requeridos, ...opcionales];
    return {
      idEjercicio: Number(detalle.idEjercicio),
      tipoEjercicio: detalle.tipoEjercicio,
      diaProgramado: null,
      diaSemana: Number(detalle.diaSemana),
      ...Object.fromEntries(CAMPOS_NUMERICOS.map((campo) => [
        campo, activos.includes(campo) && !vacio(detalle[campo]) ? Number(detalle[campo]) : null,
      ])),
      notas: detalle.notas.trim() || null,
      orden: indice + 1,
    };
  }),
});
