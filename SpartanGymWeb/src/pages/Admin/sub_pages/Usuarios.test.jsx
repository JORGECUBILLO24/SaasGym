import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Usuarios from './Usuarios';

const mocks = vi.hoisted(() => ({
  personalListar: vi.fn(),
  personalRegistrar: vi.fn(),
  sucursalesListar: vi.fn(),
  prepararImagen: vi.fn(),
  usuariosEnviarEnlace: vi.fn(),
  usuariosCambiarPassword: vi.fn(),
  usuariosDesbloquear: vi.fn(),
  personalEliminar: vi.fn(),
  personalActualizarRol: vi.fn(),
  personalActualizarSucursal: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  authStorage: { getUser: () => ({ id: 'yo' }) },
  personalApi: {
    listar: mocks.personalListar,
    registrar: mocks.personalRegistrar,
    eliminar: mocks.personalEliminar,
    actualizarRol: mocks.personalActualizarRol,
    actualizarSucursal: mocks.personalActualizarSucursal,
  },
  sucursalesApi: { listar: mocks.sucursalesListar },
  usuariosApi: {
    enviarEnlacePassword: mocks.usuariosEnviarEnlace,
    cambiarPassword: mocks.usuariosCambiarPassword,
    desbloquear: mocks.usuariosDesbloquear,
  },
}));

vi.mock('../../../utils/imagen', () => ({ prepararImagen: mocks.prepararImagen }));

const abrirRegistro = async () => {
  // Con la lista vacía, el botón para empezar está en el centro y no arriba.
  await waitFor(() => expect(screen.getByRole('button', { name: /^Registrar (personal|a la primera persona)$/ })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: /^Registrar (personal|a la primera persona)$/ }));
};
const gestionar = async (accion) => {
  fireEvent.click(await screen.findByRole('button', { name: 'Gestionar la cuenta de Carla Ruiz' }));
  fireEvent.click(screen.getByRole('button', { name: accion }));
};

describe('registro de foto del personal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.personalListar.mockResolvedValue([]);
    mocks.personalRegistrar.mockResolvedValue({});
    mocks.sucursalesListar.mockResolvedValue([{ id: 'sucursal-1', nombre: 'Central' }]);
    mocks.prepararImagen.mockResolvedValue('data:image/webp;base64,AA==');
  });

  it('abre el selector y prepara la imagen seleccionada', async () => {
    render(<Usuarios />);
    await abrirRegistro();
    const selector = screen.getByLabelText('Seleccionar foto del personal');
    const selectorClick = vi.spyOn(selector, 'click').mockImplementation(() => {});
    const abrirFoto = screen.getByRole('button', { name: 'Subir foto del personal' });

    fireEvent.click(abrirFoto);
    expect(selectorClick).toHaveBeenCalledOnce();

    const archivo = new File(['contenido'], 'foto.jpg', { type: 'image/jpeg' });
    fireEvent.change(selector, { target: { files: [archivo] } });

    await waitFor(() => {
      expect(mocks.prepararImagen).toHaveBeenCalledWith(archivo, {
        maxLado: 512,
        calidad: 0.8,
        maxBytesEntrada: 5 * 1024 * 1024,
      });
    });
    await screen.findByRole('button', { name: 'Cambiar foto del personal' });
  });
});

describe('HU-74: desbloquear una cuenta', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.personalListar.mockResolvedValue([
      { id: 'p1', nombres: 'Carla', apellidos: 'Ruiz', email: 'carla@ejemplo.com', rol: 'ROLE_RECEPCIONISTA', activo: true },
    ]);
    mocks.sucursalesListar.mockResolvedValue([{ id: 'sucursal-1', nombre: 'Central' }]);
    mocks.usuariosDesbloquear.mockResolvedValue({});
  });

  it('el administrador levanta la espera y ve la confirmación', async () => {
    render(<Usuarios />);
    await gestionar('Desbloquear');

    await waitFor(() => expect(mocks.usuariosDesbloquear).toHaveBeenCalledWith('p1'));
    expect(await screen.findByText('Carla Ruiz ya puede volver a iniciar sesión.')).toBeInTheDocument();
  });
});

describe('desactivar una cuenta del personal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.personalListar.mockResolvedValue([
      { id: 'p1', nombres: 'Carla', apellidos: 'Ruiz', email: 'carla@ejemplo.com', rol: 'ROLE_RECEPCIONISTA', activo: true },
    ]);
    mocks.sucursalesListar.mockResolvedValue([{ id: 'sucursal-1', nombre: 'Central' }]);
    mocks.personalEliminar.mockResolvedValue({});
  });

  it('pregunta con el diálogo propio y solo desactiva al confirmar', async () => {
    const confirmNavegador = vi.spyOn(window, 'confirm').mockReturnValue(false);
    render(<Usuarios />);
    await gestionar('Desactivar');

    expect(confirmNavegador).not.toHaveBeenCalled();
    expect(screen.getByRole('dialog', { name: '¿Desactivar a Carla Ruiz?' })).toBeInTheDocument();
    expect(mocks.personalEliminar).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Sí, desactivar' }));
    await waitFor(() => expect(mocks.personalEliminar).toHaveBeenCalledWith('p1'));
    expect(await screen.findByText('Carla Ruiz fue desactivado correctamente.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});

describe('registrar y cambiar la contraseña', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.personalListar.mockResolvedValue([
      { id: 'p1', nombres: 'Carla', apellidos: 'Ruiz', email: 'carla@ejemplo.com', rol: 'ROLE_RECEPCIONISTA', activo: true },
    ]);
    mocks.sucursalesListar.mockResolvedValue([{ id: 'sucursal-1', nombre: 'Central' }]);
    mocks.personalRegistrar.mockResolvedValue({});
    mocks.usuariosCambiarPassword.mockResolvedValue({});
  });

  it('señala lo que falta y, completo, envía los mismos datos de siempre', async () => {
    render(<Usuarios />);
    await abrirRegistro();
    fireEvent.click(screen.getByRole('button', { name: 'Registrar' }));
    expect(screen.getByLabelText('Nombres del empleado')).toHaveAccessibleDescription('Escribe los nombres.');
    await waitFor(() => expect(screen.getByLabelText('Nombres del empleado')).toHaveFocus());
    expect(mocks.personalRegistrar).not.toHaveBeenCalled();

    [['Nombres del empleado', 'Noel'], ['Apellidos', 'Prado'], ['Correo electrónico (usuario)', 'noel@ejemplo.com'], ['Rol en el sistema', 'Entrenador'], ['Contraseña de acceso', 'clave-larga']]
      .forEach(([etiqueta, value]) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value } }));
    fireEvent.click(screen.getByRole('button', { name: 'Registrar' }));
    expect(await screen.findByText('Noel Prado ya puede iniciar sesión con noel@ejemplo.com.')).toBeInTheDocument();
    expect(mocks.personalRegistrar).toHaveBeenCalledWith({
      nombres: 'Noel', apellidos: 'Prado', email: 'noel@ejemplo.com', telefono: '', password: 'clave-larga',
      rol: 'ROLE_ENTRENADOR', especialidad: 'Entrenador', sucursalId: 'sucursal-1', fotoUrl: '',
    });
  });

  it('una contraseña corta no se envía', async () => {
    render(<Usuarios />);
    await gestionar('Cambiar contraseña');
    const campo = screen.getByLabelText('Nueva contraseña');
    expect(campo).toHaveFocus();
    fireEvent.change(campo, { target: { value: 'corta' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar contraseña' }));
    expect(campo).toHaveAttribute('aria-invalid', 'true');
    fireEvent.change(campo, { target: { value: 'mas-larga-1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar contraseña' }));
    await waitFor(() => expect(mocks.usuariosCambiarPassword).toHaveBeenCalledWith('p1', 'mas-larga-1'));
  });
});

describe('contraseñas entre administradores', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.sucursalesListar.mockResolvedValue([]);
  });

  it.each([
    ['otro', 'otro', 0],
    ['la propia cuenta', 'yo', 1],
  ])('cambiar la contraseña de un administrador: %s', async (_caso, id, botones) => {
    mocks.personalListar.mockResolvedValue([
      { id, nombres: 'Carla', apellidos: 'Ruiz', email: 'carla@ejemplo.com', rol: 'ROLE_ADMIN', activo: true },
    ]);
    render(<Usuarios />);
    fireEvent.click(await screen.findByRole('button', { name: 'Gestionar la cuenta de Carla Ruiz' }));

    expect(screen.queryAllByRole('button', { name: 'Cambiar contraseña' })).toHaveLength(botones);
    expect(screen.getByRole('button', { name: /Enviar enlace/ })).toBeInTheDocument();
  });
});

describe('sucursal del personal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.sucursalesListar.mockResolvedValue([{ id: 'sucursal-1', nombre: 'Central' }]);
    mocks.personalRegistrar.mockResolvedValue({});
  });

  it('filtra a recepción y entrenadores sin sucursal', async () => {
    const persona = (id, nombres, rol, sucursalId) => ({ id, nombres, rol, sucursalId, email: `${id}@ejemplo.com`, activo: true });
    mocks.personalListar.mockResolvedValue([
      persona('p1', 'Carla', 'ROLE_RECEPCIONISTA', null),
      persona('p2', 'Noel', 'ROLE_ENTRENADOR', 'sucursal-1'),
      persona('p3', 'Ada', 'ROLE_ADMIN', null),
    ]);
    render(<Usuarios />);
    const filtro = await screen.findByRole('button', { name: 'Sin sucursal (1)' });
    fireEvent.click(filtro);

    expect(filtro).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: 'Gestionar la cuenta de Carla' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Gestionar la cuenta de Noel' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Gestionar la cuenta de Ada' })).not.toBeInTheDocument();
  });

  it.each([
    ['Recepcionista', 0],
    ['Entrenador', 0],
    ['Administrador', 1],
  ])('registrar sin sucursal como %s', async (rol, envios) => {
    mocks.personalListar.mockResolvedValue([]);
    render(<Usuarios />);
    await abrirRegistro();
    [['Nombres del empleado', 'Noel'], ['Apellidos', 'Prado'], ['Correo electrónico (usuario)', 'noel@ejemplo.com'], ['Rol en el sistema', rol], ['Contraseña de acceso', 'clave-larga']]
      .forEach(([etiqueta, value]) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value } }));
    fireEvent.change(screen.getByLabelText(/Sucursal asignada/), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Registrar' }));

    if (!envios) {
      expect(screen.getByLabelText(/Sucursal asignada/))
        .toHaveAccessibleDescription('Elige la sucursal: es obligatoria para recepción y entrenadores.');
    }
    await waitFor(() => expect(mocks.personalRegistrar).toHaveBeenCalledTimes(envios));
  });
});
