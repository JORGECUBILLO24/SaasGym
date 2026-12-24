import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Rutinas from './Rutinas';

const mocks = vi.hoisted(() => ({ listar: vi.fn(), crear: vi.fn(), crearGlobal: vi.fn(), quitar: vi.fn() }));

vi.mock('../../../services/api', () => ({
  personalApi: {
    listar: vi.fn(() => Promise.resolve([
      { id: 'p2', nombres: 'Ana', apellidos: 'Demo', rol: 'ROLE_ADMIN', activo: true },
      { id: 'p1', nombres: 'Luis', apellidos: 'Demo', rol: 'ROLE_ENTRENADOR', activo: true },
      { id: 'p3', nombres: 'Eva', apellidos: 'Demo', rol: 'ROLE_RECEPCIONISTA', activo: true },
    ])),
  },
  sociosApi: { listar: vi.fn(() => Promise.resolve([{ id: 'c1', nombres: 'Socio', apellidos: 'Demo', email: 'socio@ejemplo.com' }])) },
  catalogoApi: { ejercicios: vi.fn(() => Promise.resolve([
    { id: 1, nombre: 'Sentadilla', grupoMuscular: { id: 1, nombre: 'Pierna' } },
    { id: 2, nombre: 'Remo con barra', grupoMuscular: { id: 2, nombre: 'Espalda' } },
    { id: 3, nombre: 'Cinta de correr', categoria: 'Cardio', grupoMuscular: { id: 3, nombre: 'Cardio' } },
    { id: 4, nombre: 'Press militar', grupoMuscular: { id: 4, nombre: 'Hombros' } },
  ])) },
  rutinasApi: { listar: mocks.listar, crear: mocks.crear, crearGlobal: mocks.crearGlobal, quitar: mocks.quitar },
  urlArchivoApi: (ruta) => ruta,
}));

const GUARDADA = {
  id: 'r1', nombre: 'Pierna fuerte', tipoRutina: 'Fuerza', generoObjetivo: 'Mujeres', objetivo: 'Ganar fuerza', socio: 'Rosa Demo', entrenador: 'Luis Demo',
  esGlobal: false, fechaInicio: '2026-12-01', fechaFin: '2026-12-29', progresoSemana: 0.5,
  ejercicios: [{ ejercicioId: 1, ejercicio: 'Sentadilla', tipoEjercicio: 'Fuerza', diaSemana: 3, series: 5, repeticiones: 5, pesoSugeridoKg: 40, tiempoDescansoSegundos: 120, notas: 'Espalda recta' }],
};

const abrir = async () => {
  render(<Rutinas />);
  fireEvent.click(await screen.findByRole('button', { name: 'Armar la primera rutina' }));
};
const anadir = (nombre) => {
  fireEvent.focus(screen.getByPlaceholderText(/^Busca:/));
  fireEvent.click(screen.getByRole('option', { name: new RegExp(nombre) }));
};
const elegirSocio = () => {
  fireEvent.change(screen.getByPlaceholderText('Escribe nombre, correo o teléfono'), { target: { value: 'socio' } });
  fireEvent.click(screen.getByRole('option', { name: /Socio Demo/ }));
};
const enviar = (nombre = 'Asignar rutina') => fireEvent.click(screen.getByRole('button', { name: nombre }));

beforeEach(() => {
  vi.clearAllMocks();
  mocks.listar.mockResolvedValue([]);
  mocks.crear.mockResolvedValue({});
  mocks.crearGlobal.mockResolvedValue({ rutinasCreadas: 3 });
});

describe('armar una rutina', () => {
  it('basta con elegir socio y ejercicio: lo demás ya viene puesto', async () => {
    await abrir();
    elegirSocio();
    anadir('Sentadilla');
    enviar();

    expect(await screen.findByText('Rutina personal asignada.')).toBeInTheDocument();
    expect(mocks.crear).toHaveBeenCalledWith({
      idSocio: 'c1', idEntrenador: 'p1', esGlobal: false,
      nombre: 'Rutina mixta - Hipertrofia', imagenUrl: null, tipoRutina: 'Hipertrofia', generoObjetivo: 'Todos',
      fechaInicio: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/), fechaFin: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      objetivo: 'Plan equilibrado adaptable para cualquier socio.', notas: null,
      detalles: [{
        idEjercicio: 1, tipoEjercicio: 'Fuerza', diaProgramado: null, diaSemana: 1, series: 3, repeticiones: 12,
        pesoSugeridoKg: null, tiempoDescansoSegundos: 60, velocidadNivel: null, inclinacion: null, duracionSegundos: null, distanciaMetros: null,
        notas: null, orden: 1,
      }],
    }, expect.any(String));
    expect(screen.queryByText(/correo/i)).not.toBeInTheDocument();
  });

  it('si esa rutina ya estaba asignada, avisa que no se creó otra', async () => {
    mocks.crear.mockResolvedValue({ repetido: true });
    await abrir();
    elegirSocio();
    anadir('Sentadilla');
    enviar();

    expect(await screen.findByText('Esa rutina ya estaba asignada: no se creó otra.')).toBeInTheDocument();
  });

  it('para todos no pide socio y dice a cuántos llegó', async () => {
    await abrir();
    fireEvent.click(screen.getByRole('button', { name: 'Todos los socios' }));
    anadir('Sentadilla');
    enviar('Asignar a todos');
    expect(await screen.findByText('Rutina global asignada a 3 socios activos.')).toBeInTheDocument();
    expect(mocks.crearGlobal).toHaveBeenCalledWith(expect.objectContaining({ idSocio: null, esGlobal: true }), expect.any(String));
  });

  it('si falta algo lo dice junto al campo y no envía', async () => {
    await abrir();
    enviar();
    expect(screen.getByText('Elige al socio que hará la rutina.')).toBeInTheDocument();
    expect(screen.getByText('Añade al menos un ejercicio.')).toBeInTheDocument();
    expect(mocks.crear).not.toHaveBeenCalled();
    await waitFor(() => expect(screen.getByPlaceholderText('Escribe nombre, correo o teléfono')).toHaveFocus());
  });

  it('un cardio sin duración se marca en su día aunque se esté viendo otro', async () => {
    await abrir();
    elegirSocio();
    anadir('Remo');
    fireEvent.change(screen.getByLabelText('Tipo de ejercicio'), { target: { value: 'Cardio' } });
    fireEvent.click(screen.getByRole('button', { name: /^Martes/ }));
    enviar();
    expect(screen.getByLabelText('Duración (s)')).toHaveAttribute('aria-invalid', 'true');
    expect(mocks.crear).not.toHaveBeenCalled();
  });

  it('copia un día entero a otro', async () => {
    await abrir();
    elegirSocio();
    anadir('Sentadilla');
    anadir('Remo');
    fireEvent.change(screen.getByLabelText('Copiar este día a'), { target: { value: '4' } });
    expect(screen.getByRole('button', { name: 'Jueves: 2 ejercicios' })).toHaveAttribute('aria-pressed', 'true');
    enviar();
    await waitFor(() => expect(mocks.crear).toHaveBeenCalled());
    expect(mocks.crear.mock.calls[0][0].detalles.map((d) => [d.diaSemana, d.idEjercicio, d.orden])).toEqual([[1, 1, 1], [1, 2, 2], [4, 1, 3], [4, 2, 4]]);
  });

  it('al copiar un día omite lo que el destino ya tiene y dice cuál', async () => {
    await abrir();
    elegirSocio();
    anadir('Sentadilla');
    anadir('Remo');
    fireEvent.click(screen.getByRole('button', { name: /^Martes/ }));
    anadir('Sentadilla');
    fireEvent.click(screen.getByRole('button', { name: /^Lunes/ }));

    fireEvent.change(screen.getByLabelText('Copiar este día a'), { target: { value: '2' } });

    expect(screen.getByText('No se copió Sentadilla: ya está en el martes.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Martes: 2 ejercicios' })).toHaveAttribute('aria-pressed', 'true');
    enviar();
    await waitFor(() => expect(mocks.crear).toHaveBeenCalled());
    expect(mocks.crear.mock.calls[0][0].detalles.map((d) => [d.diaSemana, d.idEjercicio])).toEqual([[1, 1], [1, 2], [2, 1], [2, 2]]);
  });

  it('si el destino ya tiene todo, no copia nada y nombra cada uno', async () => {
    await abrir();
    anadir('Sentadilla');
    anadir('Remo');
    fireEvent.change(screen.getByLabelText('Copiar este día a'), { target: { value: '4' } });
    fireEvent.change(screen.getByLabelText('Copiar este día a'), { target: { value: '1' } });

    expect(screen.getByText('No se copiaron Sentadilla y Remo con barra: ya están en el lunes.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Lunes: 2 ejercicios' })).toBeInTheDocument();
  });

  it('no deja añadir dos veces el mismo ejercicio al mismo día, pero sí en otro', async () => {
    await abrir();
    anadir('Sentadilla');
    anadir('Sentadilla');

    expect(screen.getByText('Sentadilla ya está en el lunes.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Lunes: 1 ejercicio' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Jueves/ }));
    expect(screen.queryByText('Sentadilla ya está en el lunes.')).not.toBeInTheDocument();
    anadir('Sentadilla');
    expect(screen.getByRole('button', { name: 'Jueves: 1 ejercicio' })).toBeInTheDocument();
  });

  it('el nombre sugerido sigue al tipo, y el que se escribe no se toca', async () => {
    await abrir();
    const nombre = screen.getByLabelText('Nombre');
    fireEvent.click(screen.getByRole('button', { name: 'Mujer' }));
    expect(nombre).toHaveValue('Rutina mujer - Hipertrofia');
    fireEvent.change(nombre, { target: { value: 'La de Rosa' } });
    fireEvent.change(screen.getByLabelText('Tipo'), { target: { value: 'Fuerza' } });
    expect(nombre).toHaveValue('La de Rosa');
  });

  it('volver a la lista no borra lo que se llevaba', async () => {
    await abrir();
    anadir('Sentadilla');
    fireEvent.click(screen.getByRole('button', { name: 'Volver a rutinas' }));
    fireEvent.click(screen.getByRole('button', { name: 'Armar la primera rutina' }));
    expect(screen.getByRole('button', { name: 'Lunes: 1 ejercicio' })).toBeInTheDocument();
  });

  it('solo ofrece administradores y entrenadores, con el rol en español', async () => {
    await abrir();
    expect([...screen.getByLabelText('Entrenador').options].map((o) => o.text))
      .toEqual(['Selecciona entrenador', 'Luis Demo - Entrenador', 'Ana Demo - Administrador']);
  });
});

describe('rutinas asignadas', () => {
  beforeEach(() => mocks.listar.mockResolvedValue([GUARDADA, { ...GUARDADA, id: 'r2', nombre: 'General', esGlobal: true, socio: 'Pablo Demo' }]));

  it('se filtran por texto y por alcance', async () => {
    render(<Rutinas />);
    const tabla = await screen.findByRole('table', { name: 'Rutinas asignadas' });
    fireEvent.change(screen.getByLabelText(/^Buscar por/), { target: { value: 'rosa' } });
    expect(within(tabla).getAllByRole('row')).toHaveLength(2);
    fireEvent.click(screen.getByRole('button', { name: 'Para todos' }));
    expect(screen.getByText('Sin resultados')).toBeInTheDocument();
  });

  it('una rutina sirve de base para otra: solo falta el socio', async () => {
    render(<Rutinas />);
    fireEvent.click(await screen.findByRole('button', { name: 'Usar Pierna fuerte de base' }));
    expect(screen.getByRole('button', { name: 'Miércoles: 1 ejercicio' })).toHaveAttribute('aria-pressed', 'true');
    elegirSocio();
    enviar();
    await waitFor(() => expect(mocks.crear).toHaveBeenCalled());
    expect(mocks.crear.mock.calls[0][0]).toMatchObject({
      idSocio: 'c1', nombre: 'Pierna fuerte', tipoRutina: 'Fuerza', generoObjetivo: 'Mujeres',
      detalles: [{ idEjercicio: 1, diaSemana: 3, series: 5, repeticiones: 5, pesoSugeridoKg: 40, tiempoDescansoSegundos: 120, notas: 'Espalda recta' }],
    });
  });
});

describe('la lista de rutinas asignadas', () => {
  it('marca las vencidas', async () => {
    mocks.listar.mockResolvedValue([{ ...GUARDADA, fechaInicio: '2020-01-01', fechaFin: '2020-02-01' }, { ...GUARDADA, id: 'r2', nombre: 'Sin final', fechaFin: null }]);
    render(<Rutinas />);
    const filas = await screen.findAllByRole('row');
    expect(within(filas[1]).getByText('Vencida')).toBeInTheDocument();
    expect(within(filas[2]).queryByText('Vencida')).not.toBeInTheDocument();
  });

  it('quitar una rutina pregunta antes y la saca de la lista', async () => {
    mocks.listar.mockResolvedValue([GUARDADA]);
    mocks.quitar.mockResolvedValue(undefined);
    render(<Rutinas />);
    fireEvent.click(await screen.findByRole('button', { name: 'Quitar rutina Pierna fuerte de Rosa Demo' }));

    const dialogo = screen.getByRole('dialog');
    expect(dialogo).toHaveTextContent('Lo que ya entrenó con ella no se borra');
    expect(mocks.quitar).not.toHaveBeenCalled();
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Quitar rutina' }));

    expect(await screen.findByText('Rutina quitada.')).toBeInTheDocument();
    expect(mocks.quitar).toHaveBeenCalledWith('r1');
    expect(screen.queryByText('Pierna fuerte')).not.toBeInTheDocument();
  });
});

describe('tipo de cada ejercicio', () => {
  it('sale de la categoría: uno de cardio pide duración y no series', async () => {
    await abrir();
    elegirSocio();
    anadir('Cinta de correr');
    enviar();

    await screen.findByText('Rutina personal asignada.');
    expect(mocks.crear.mock.calls[0][0].detalles[0]).toMatchObject({ tipoEjercicio: 'Cardio', duracionSegundos: 600, series: null });
  });

  it('al usar de base uno que no corresponde, avisa y ofrece corregirlo', async () => {
    mocks.listar.mockResolvedValue([{ ...GUARDADA, ejercicios: [{ ejercicioId: 4, ejercicio: 'Press militar', tipoEjercicio: 'Cardio', diaSemana: 1, duracionSegundos: 300 }] }]);
    render(<Rutinas />);
    fireEvent.click(await screen.findByRole('button', { name: 'Usar Pierna fuerte de base' }));

    expect(screen.getByText(/Press militar está como Cardio/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar Press militar a Fuerza' }));
    expect(screen.queryByText(/está como Cardio/)).not.toBeInTheDocument();

    elegirSocio();
    enviar();
    await screen.findByText('Rutina personal asignada.');
    expect(mocks.crear.mock.calls[0][0].detalles[0]).toMatchObject({ tipoEjercicio: 'Fuerza', series: 3, repeticiones: 12, duracionSegundos: null });
  });
});

describe('nombre sugerido', () => {
  it('escribe Definición con tilde', async () => {
    await abrir();
    fireEvent.change(screen.getByLabelText('Tipo'), { target: { value: 'Definicion' } });
    expect(screen.getByLabelText('Nombre')).toHaveValue('Rutina mixta - Definición');
  });
});
