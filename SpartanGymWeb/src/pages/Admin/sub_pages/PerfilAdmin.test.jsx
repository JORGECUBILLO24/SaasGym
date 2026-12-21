import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PerfilAdmin from './PerfilAdmin';

const mocks = vi.hoisted(() => ({ actualizarPerfil: vi.fn(), cerrarSesionServidor: vi.fn() }));

vi.mock('../../../services/api', () => ({
  asistenciasApi: {},
  authStorage: { getUser: () => ({ email: 'admin@ejemplo.com' }), clear: vi.fn() },
  cerrarSesionServidor: mocks.cerrarSesionServidor,
  operacionApi: { perfil: () => Promise.resolve({ fotoUrl: '' }) },
  personalApi: { actualizarPerfil: mocks.actualizarPerfil },
  sociosApi: { listar: () => Promise.resolve([]) },
  sucursalesApi: { listar: () => Promise.resolve([]) },
}));

vi.mock('../../../context/SucursalContext', () => ({
  useSucursalGlobal: () => ({ sucursalActivaId: null, setSucursalActivaId: vi.fn() }),
}));

const ETIQUETA_PASSWORD = /contraseña actual/i;

const escribirCorreo = (correo) => fireEvent.change(
  screen.getByLabelText('Correo administrativo'),
  { target: { value: correo } },
);
const guardar = () => fireEvent.click(screen.getByRole('button', { name: /guardar datos/i }));

describe('perfil del administrador: cambiar el correo', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    window.localStorage.clear();
    window.localStorage.setItem('saasGym.currentAccount', JSON.stringify({ username: 'admin@ejemplo.com', role: 'Administrador' }));
    mocks.actualizarPerfil.mockResolvedValue({});
  });

  it('sin cambiar el correo no pide ni envía la contraseña', async () => {
    render(<PerfilAdmin />);
    escribirCorreo('Admin@Ejemplo.com');

    expect(screen.queryByLabelText(ETIQUETA_PASSWORD)).not.toBeInTheDocument();
    guardar();

    await waitFor(() => expect(mocks.actualizarPerfil).toHaveBeenCalled());
    expect(mocks.actualizarPerfil.mock.calls[0][0].passwordActual).toBeUndefined();
  });

  it('al cambiarlo pide la contraseña, la envía y no la guarda en el navegador', async () => {
    render(<PerfilAdmin />);
    escribirCorreo('nuevo@ejemplo.com');
    fireEvent.change(screen.getByLabelText(ETIQUETA_PASSWORD), { target: { value: 'ClaveDePrueba1!' } });
    guardar();

    await waitFor(() => expect(mocks.cerrarSesionServidor).toHaveBeenCalled());
    expect(mocks.actualizarPerfil).toHaveBeenCalledWith(expect.objectContaining({
      email: 'nuevo@ejemplo.com',
      passwordActual: 'ClaveDePrueba1!',
    }));
    expect(JSON.stringify(window.localStorage)).not.toContain('ClaveDePrueba1!');
  });

  it('si la contraseña es incorrecta muestra el motivo y no cierra la sesión', async () => {
    mocks.actualizarPerfil.mockRejectedValue(new Error('La contraseña actual no es correcta.'));
    render(<PerfilAdmin />);
    escribirCorreo('nuevo@ejemplo.com');
    fireEvent.change(screen.getByLabelText(ETIQUETA_PASSWORD), { target: { value: 'mala' } });
    guardar();

    expect(await screen.findByRole('alert')).toHaveTextContent('La contraseña actual no es correcta.');
    expect(mocks.cerrarSesionServidor).not.toHaveBeenCalled();
  });
});
