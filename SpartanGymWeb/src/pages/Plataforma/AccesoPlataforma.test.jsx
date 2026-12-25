import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import AccesoPlataforma from './AccesoPlataforma';

const mocks = vi.hoisted(() => ({ loginPlataforma: vi.fn(), setSession: vi.fn() }));

vi.mock('../../services/api', () => ({
  authApi: { loginPlataforma: mocks.loginPlataforma },
  authStorage: { setSession: mocks.setSession },
}));
vi.mock('../../utils/despertarApi', () => ({
  useDespertarApi: () => ({ activando: false, reintentar: vi.fn() }),
  esErrorDeArranque: () => false,
  MENSAJE_ACTIVANDO: 'Activando',
}));

const SESION = { id: 'p1', email: 'plataforma@ejemplo.com', rol: 'ROLE_SUPERADMIN', debeCambiarPassword: false };

const renderizar = () => render(
  <MemoryRouter initialEntries={['/plataforma/acceso']}>
    <Routes>
      <Route path="/plataforma/acceso" element={<AccesoPlataforma />} />
      <Route path="/plataforma" element={<p>Panel de plataforma</p>} />
      <Route path="/cambiar-contrasena" element={<p>Cambiar contraseña</p>} />
    </Routes>
  </MemoryRouter>,
);

const entrar = () => {
  fireEvent.change(screen.getByLabelText('Correo electrónico'), { target: { value: ' plataforma@ejemplo.com ' } });
  fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'clave-de-prueba' } });
  fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));
};

describe('acceso a la plataforma', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  it('pide solo correo y contraseña, sin gimnasio ni rol', () => {
    const { container } = renderizar();
    expect(container.querySelectorAll('input, select')).toHaveLength(2);
    expect(screen.queryByText(/slug/i)).not.toBeInTheDocument();
  });

  it('al entrar lleva a /plataforma y guarda la sesión', async () => {
    mocks.loginPlataforma.mockResolvedValue(SESION);
    renderizar();
    entrar();
    expect(await screen.findByText('Panel de plataforma')).toBeInTheDocument();
    expect(mocks.loginPlataforma).toHaveBeenCalledWith('plataforma@ejemplo.com', 'clave-de-prueba');
    expect(mocks.setSession).toHaveBeenCalledWith(SESION);
  });

  it('con la contraseña pendiente de cambiar, primero la cambia', async () => {
    mocks.loginPlataforma.mockResolvedValue({ ...SESION, debeCambiarPassword: true });
    renderizar();
    entrar();
    expect(await screen.findByText('Cambiar contraseña')).toBeInTheDocument();
  });

  it('muestra el mensaje de la API y no guarda nada', async () => {
    mocks.loginPlataforma.mockRejectedValue(Object.assign(new Error('Correo o contraseña incorrectos.'), { status: 400 }));
    renderizar();
    entrar();
    expect(await screen.findByRole('alert')).toHaveTextContent('Correo o contraseña incorrectos.');
    expect(mocks.setSession).not.toHaveBeenCalled();
  });

  it('si la cuenta tiene código, lo pide después de la contraseña', async () => {
    mocks.loginPlataforma.mockRejectedValueOnce(Object.assign(new Error('Escribe el código.'), { status: 403, codigo: 'FALTA_CODIGO' }));
    renderizar();
    entrar();
    const codigo = await screen.findByLabelText('Código de tu aplicación o de respaldo');
    expect(codigo).toHaveFocus();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();

    mocks.loginPlataforma.mockResolvedValue(SESION);
    fireEvent.change(codigo, { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByText('Panel de plataforma')).toBeInTheDocument();
    expect(mocks.loginPlataforma).toHaveBeenLastCalledWith('plataforma@ejemplo.com', 'clave-de-prueba', '123456');
  });

  it('un fallo de conexión no culpa a la contraseña', async () => {
    mocks.loginPlataforma.mockRejectedValue(new TypeError('Failed to fetch'));
    renderizar();
    entrar();
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo conectar');
  });

  it('ofrece la entrada de los gimnasios a quien llegó aquí por error', () => {
    renderizar();
    expect(screen.getByRole('link', { name: /gimnasio/i })).toHaveAttribute('href', '/login');
  });
});
