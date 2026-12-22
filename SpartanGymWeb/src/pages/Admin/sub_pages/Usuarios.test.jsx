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
    const selector = await screen.findByLabelText('Seleccionar foto del personal');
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
    fireEvent.click(await screen.findByRole('button', { name: 'Desbloquear la cuenta de Carla Ruiz' }));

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
    fireEvent.click(await screen.findByRole('button', { name: 'Desactivar Carla Ruiz' }));

    expect(confirmNavegador).not.toHaveBeenCalled();
    expect(screen.getByRole('dialog', { name: '¿Desactivar a Carla Ruiz?' })).toBeInTheDocument();
    expect(mocks.personalEliminar).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Sí, desactivar' }));
    await waitFor(() => expect(mocks.personalEliminar).toHaveBeenCalledWith('p1'));
    expect(await screen.findByText('Carla Ruiz fue desactivado correctamente.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
