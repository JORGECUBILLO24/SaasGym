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
