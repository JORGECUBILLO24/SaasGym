import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import EditarSocioModal from './EditarSocioModal';

const mocks = vi.hoisted(() => ({
  actualizar: vi.fn(),
  cambios: vi.fn(),
  asignarEntrenador: vi.fn(),
  listarPersonal: vi.fn(),
  cambiarSucursal: vi.fn(),
  listarSucursales: vi.fn(),
}));

vi.mock('../services/api', () => ({
  sociosApi: {
    actualizar: mocks.actualizar,
    cambios: mocks.cambios,
    asignarEntrenador: mocks.asignarEntrenador,
    cambiarSucursal: mocks.cambiarSucursal,
  },
  sucursalesApi: { listar: mocks.listarSucursales },
  personalApi: { listar: mocks.listarPersonal },
}));

const socio = {
  id: 'socio-1',
  nombres: 'Ana',
  apellidos: 'López',
  email: 'ana@ejemplo.com',
  telefono: '+505 8888 0000',
  direccion: null,
  cedula: '0010101900001A',
};

describe('HU-08 editar datos del socio', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.cambios.mockResolvedValue([
      { fecha: '2026-12-03T22:30:00Z', actorEmail: 'recepcion@ejemplo.com', campos: ['teléfono', 'dirección'] },
    ]);
    mocks.listarPersonal.mockResolvedValue([]);
    mocks.asignarEntrenador.mockResolvedValue(undefined);
  });

  it('precarga los datos, muestra quién hizo el último cambio y envía los datos limpios', async () => {
    const actualizado = { ...socio, telefono: '+505 8888 1111', direccion: 'Del parque 2c al sur' };
    mocks.actualizar.mockResolvedValue(actualizado);
    const onGuardado = vi.fn();
    render(<EditarSocioModal socio={socio} onCerrar={vi.fn()} onGuardado={onGuardado} />);

    expect(screen.getByLabelText('Nombres')).toHaveValue('Ana');
    expect(screen.getByLabelText('Correo electrónico')).toHaveValue('ana@ejemplo.com');
    expect(await screen.findByText(/recepcion@ejemplo\.com · teléfono, dirección/)).toBeInTheDocument();
    expect(mocks.cambios).toHaveBeenCalledWith('socio-1');

    fireEvent.change(screen.getByLabelText('Teléfono'), { target: { value: ' +505 8888 1111 ' } });
    fireEvent.change(screen.getByLabelText('Dirección'), { target: { value: 'Del parque 2c al sur' } });
    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));

    await waitFor(() => expect(onGuardado).toHaveBeenCalledWith(actualizado, { cambiaCorreo: false }));
    expect(mocks.actualizar).toHaveBeenCalledWith('socio-1', {
      nombres: 'Ana',
      apellidos: 'López',
      email: 'ana@ejemplo.com',
      telefono: '+505 8888 1111',
      direccion: 'Del parque 2c al sur',
      cedula: '0010101900001A',
    });
  });

  it('avisa que cambiar el correo cierra las sesiones y muestra el error de correo repetido', async () => {
    mocks.actualizar.mockRejectedValue(new Error('Ese correo ya lo usa otra cuenta.'));
    const onGuardado = vi.fn();
    render(<EditarSocioModal socio={socio} onCerrar={vi.fn()} onGuardado={onGuardado} />);

    fireEvent.change(screen.getByLabelText('Correo electrónico'), { target: { value: 'otro@ejemplo.com' } });
    expect(screen.getByText(/deberá entrar con el correo nuevo/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ese correo ya lo usa otra cuenta.');
    expect(onGuardado).not.toHaveBeenCalled();
  });

  it('se cierra con Escape', async () => {
    const onCerrar = vi.fn();
    render(<EditarSocioModal socio={socio} onCerrar={onCerrar} onGuardado={vi.fn()} />);
    await screen.findByText(/recepcion@ejemplo\.com/);

    fireEvent.keyDown(window, { key: 'Escape' });

    expect(onCerrar).toHaveBeenCalledOnce();
  });
});

describe('cambiar la sucursal de un socio', () => {
  const conSede = { ...socio, sucursalId: 'central', sucursal: 'Central', entrenadorAsignadoId: 'e1', entrenadorAsignado: 'Carla Ruiz' };
  const entrenadora = (sucursalId) => ({ id: 'e1', nombres: 'Carla', apellidos: 'Ruiz', rol: 'ROLE_ENTRENADOR', activo: true, sucursalId });

  beforeEach(() => {
    vi.clearAllMocks();
    mocks.cambios.mockResolvedValue([]);
    mocks.listarPersonal.mockResolvedValue([entrenadora('central')]);
    mocks.listarSucursales.mockResolvedValue([{ id: 'central', nombre: 'Central' }, { id: 'norte', nombre: 'Norte' }]);
    mocks.actualizar.mockResolvedValue({ ...conSede });
    mocks.cambiarSucursal.mockResolvedValue({ ...conSede, sucursalId: 'norte', sucursal: 'Norte' });
    mocks.asignarEntrenador.mockResolvedValue(undefined);
  });

  const abrir = async () => {
    const onGuardado = vi.fn();
    render(<EditarSocioModal socio={conSede} puedeCambiarSucursal onCerrar={vi.fn()} onGuardado={onGuardado} />);
    await screen.findByRole('option', { name: 'Norte' });
    await screen.findByRole('option', { name: 'Carla Ruiz' });
    return onGuardado;
  };
  const elegirNorte = () => fireEvent.change(screen.getByLabelText('Sucursal'), { target: { value: 'norte' } });

  it('avisa antes de guardar que el entrenador se quita y el chat queda en solo lectura', async () => {
    const onGuardado = await abrir();
    expect(screen.queryByText(/solo lectura/)).not.toBeInTheDocument();
    elegirNorte();

    expect(screen.getByRole('alert')).toHaveTextContent(/Carla Ruiz.*otra sucursal.*solo lectura/);
    expect(mocks.cambiarSucursal).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y quitar entrenador' }));

    await waitFor(() => expect(onGuardado).toHaveBeenCalled());
    expect(mocks.cambiarSucursal).toHaveBeenCalledWith('socio-1', 'norte', true);
    expect(mocks.asignarEntrenador).toHaveBeenCalledWith('socio-1', null);
    expect(onGuardado.mock.calls[0][0]).toMatchObject({ sucursalId: 'norte', entrenadorAsignadoId: null });
  });

  it('un entrenador sin sucursal se queda, sin aviso', async () => {
    mocks.listarPersonal.mockResolvedValue([entrenadora(null)]);
    const onGuardado = await abrir();
    elegirNorte();

    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));
    await waitFor(() => expect(onGuardado).toHaveBeenCalled());
    expect(mocks.cambiarSucursal).toHaveBeenCalledWith('socio-1', 'norte', false);
    expect(mocks.asignarEntrenador).toHaveBeenCalledWith('socio-1', 'e1');
  });

  it('sin tocar la sucursal no la envía', async () => {
    const onGuardado = await abrir();
    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));
    await waitFor(() => expect(onGuardado).toHaveBeenCalled());
    expect(mocks.cambiarSucursal).not.toHaveBeenCalled();
  });

  it('recepción no puede cambiarla', async () => {
    render(<EditarSocioModal socio={conSede} onCerrar={vi.fn()} onGuardado={vi.fn()} />);
    await screen.findByRole('option', { name: 'Carla Ruiz' });
    expect(screen.queryByLabelText('Sucursal')).not.toBeInTheDocument();
  });
});

describe('cuando algo falla después de guardar los datos', () => {
  const conSede = { ...socio, sucursalId: 'central', entrenadorAsignadoId: 'e1', entrenadorAsignado: 'Carla Ruiz' };
  const guardado = { ...conSede, telefono: '+505 8888 1111' };

  beforeEach(() => {
    vi.clearAllMocks();
    mocks.cambios.mockResolvedValue([]);
    mocks.listarPersonal.mockResolvedValue([
      { id: 'e1', nombres: 'Carla', apellidos: 'Ruiz', rol: 'ROLE_ENTRENADOR', activo: true, sucursalId: 'central' },
    ]);
    mocks.listarSucursales.mockResolvedValue([{ id: 'central', nombre: 'Central' }, { id: 'norte', nombre: 'Norte' }]);
    mocks.actualizar.mockResolvedValue(guardado);
    mocks.cambiarSucursal.mockResolvedValue({ ...guardado, sucursalId: 'norte', sucursal: 'Norte' });
    mocks.asignarEntrenador.mockResolvedValue(undefined);
  });

  const guardarEnNorte = async () => {
    const onGuardado = vi.fn();
    const onCerrar = vi.fn();
    render(<EditarSocioModal socio={conSede} puedeCambiarSucursal onCerrar={onCerrar} onGuardado={onGuardado} />);
    await screen.findByRole('option', { name: 'Norte' });
    await screen.findByRole('option', { name: 'Carla Ruiz' });
    fireEvent.change(screen.getByLabelText('Sucursal'), { target: { value: 'norte' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y quitar entrenador' }));
    return { onGuardado, onCerrar };
  };
  const cancelar = () => fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));

  it('falla la sucursal: dice que los datos sí y la sucursal y el entrenador no', async () => {
    mocks.cambiarSucursal.mockRejectedValue(new Error('Sucursal no encontrada'));
    const { onGuardado, onCerrar } = await guardarEnNorte();

    expect(await screen.findByText(
      'Se guardaron los datos del socio. No se cambió la sucursal ni el entrenador: Sucursal no encontrada',
    )).toBeInTheDocument();
    expect(mocks.asignarEntrenador).not.toHaveBeenCalled();
    cancelar();
    // Al cerrar, la pantalla de atrás recibe lo que sí quedó guardado.
    expect(onGuardado).toHaveBeenCalledWith(guardado, { cambiaCorreo: false });
    expect(onCerrar).not.toHaveBeenCalled();
  });

  it('falla el entrenador: la sucursal ya quedó y al reintentar no se envía otra vez', async () => {
    mocks.asignarEntrenador.mockRejectedValueOnce(new Error('Sin conexión'));
    // Como la API: al reintentar, los datos ya vuelven con la sucursal que quedó guardada.
    mocks.actualizar.mockResolvedValueOnce(guardado).mockResolvedValue({ ...guardado, sucursalId: 'norte' });
    const { onGuardado } = await guardarEnNorte();

    expect(await screen.findByText(
      'Se guardaron los datos y la sucursal; el socio quedó sin su entrenador anterior. No se pudo confirmar la asignación de entrenador: Sin conexión',
    )).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));
    await waitFor(() => expect(onGuardado).toHaveBeenCalled());
    expect(mocks.cambiarSucursal).toHaveBeenCalledTimes(1);
    expect(mocks.asignarEntrenador).toHaveBeenLastCalledWith('socio-1', null);
    expect(onGuardado.mock.calls[0][0]).toMatchObject({ sucursalId: 'norte' });
  });

  it('sin respuesta del servidor no da la sucursal por fallida', async () => {
    mocks.cambiarSucursal.mockRejectedValue(Object.assign(new Error('Sin conexión'), { sinRespuesta: true }));
    await guardarEnNorte();

    expect(await screen.findByText(
      'Se guardaron los datos del socio. No hubo respuesta al cambiar la sucursal: revisa la ficha antes de repetirlo.',
    )).toBeInTheDocument();
  });

  it('si fallan los datos, nada queda guardado y cerrar solo cierra', async () => {
    mocks.actualizar.mockRejectedValue(new Error('Ese correo ya lo usa otra cuenta.'));
    const { onGuardado, onCerrar } = await guardarEnNorte();

    expect(await screen.findByText('Ese correo ya lo usa otra cuenta.')).toBeInTheDocument();
    cancelar();
    expect(onCerrar).toHaveBeenCalled();
    expect(onGuardado).not.toHaveBeenCalled();
  });
});
