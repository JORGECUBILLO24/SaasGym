import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SucursalProvider } from '../../../context/SucursalContext';
import PerfilAdmin from './PerfilAdmin';

const mocks = vi.hoisted(() => ({
  perfil: vi.fn(),
  actualizarFoto: vi.fn(),
  actualizarPerfil: vi.fn(),
  cambiarPassword: vi.fn(),
  cerrarSesionServidor: vi.fn(),
  listarSucursales: vi.fn(),
  setSession: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  authApi: { cambiarPassword: mocks.cambiarPassword },
  authStorage: { getUser: () => ({ email: 'admin@ejemplo.com' }), clear: vi.fn(), setSession: mocks.setSession },
  cerrarSesionServidor: mocks.cerrarSesionServidor,
  operacionApi: { perfil: mocks.perfil, actualizarFoto: mocks.actualizarFoto },
  personalApi: { actualizarPerfil: mocks.actualizarPerfil },
  sucursalesApi: { listar: mocks.listarSucursales },
}));

const PERFIL = {
  nombres: 'Ana María',
  apellidos: 'Ruiz Prado',
  email: 'admin@ejemplo.com',
  telefono: '+505 1111 2222',
  rol: 'ROLE_ADMIN',
  fotoUrl: '',
};
const SUCURSALES = [{ id: 'suc-1', nombre: 'Centro' }, { id: 'suc-2', nombre: 'Norte' }];

const abrir = async () => {
  render(<MemoryRouter><SucursalProvider><PerfilAdmin /></SucursalProvider></MemoryRouter>);
  await waitFor(() => expect(screen.getByLabelText('Nombres')).toHaveValue('Ana María'));
};
const escribir = (etiqueta, valor) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value: valor } });
const guardar = () => fireEvent.click(screen.getByRole('button', { name: /guardar datos/i }));
const CLAVE_PARA_CORREO = /contraseña actual \(para cambiar el correo\)/i;

beforeEach(() => {
  vi.clearAllMocks();
  window.localStorage.clear();
  window.localStorage.setItem('saasGym.currentAccount', JSON.stringify({ username: 'admin@ejemplo.com', role: 'Administrador' }));
  mocks.perfil.mockResolvedValue(PERFIL);
  mocks.actualizarPerfil.mockResolvedValue({});
  mocks.actualizarFoto.mockResolvedValue({});
  mocks.cambiarPassword.mockResolvedValue({ id: 'u1', email: 'admin@ejemplo.com', rol: 'ROLE_ADMIN' });
  mocks.listarSucursales.mockResolvedValue(SUCURSALES);
});

describe('perfil del administrador: solo datos reales', () => {
  it('muestra lo que devuelve la API, con el rol como texto', async () => {
    window.localStorage.setItem('saasGym.adminProfile', JSON.stringify({ nombre: 'Nombre viejo', telefono: '+505 0000 0000' }));
    await abrir();

    expect(screen.getByLabelText('Apellidos')).toHaveValue('Ruiz Prado');
    expect(screen.getByLabelText('Correo')).toHaveValue('admin@ejemplo.com');
    expect(screen.getByLabelText('Teléfono')).toHaveValue('+505 1111 2222');
    expect(screen.getByText('Administrador')).toBeInTheDocument();
    expect(screen.queryByDisplayValue(/Nombre viejo|0000 0000/)).not.toBeInTheDocument();
  });

  it('no muestra cifras, paneles ni campos que la API no tiene', async () => {
    await abrir();

    expect(screen.queryByText(/datos sincronizados|efectivo|pagos pendientes|asistencias|usuarios por sucursal/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/entrenadores asignados|recepcionistas asignados|administradores creados/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/cargo|ubicaci[oó]n|sucursal principal/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /qr/i })).not.toBeInTheDocument();
  });

  it('borra del navegador lo que guardaba la versión anterior', async () => {
    window.localStorage.setItem('saasGym.adminProfile', '{"correo":"viejo@ejemplo.com"}');
    window.localStorage.setItem('saasgym_personal', '[]');
    await abrir();

    expect(window.localStorage.getItem('saasGym.adminProfile')).toBeNull();
    expect(window.localStorage.getItem('saasgym_personal')).toBeNull();
  });

  it('si la API no responde lo dice, no inventa datos y deja reintentar', async () => {
    mocks.perfil.mockRejectedValueOnce(new Error('sin red'));
    render(<MemoryRouter><SucursalProvider><PerfilAdmin /></SucursalProvider></MemoryRouter>);

    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudieron cargar tus datos');
    expect(screen.queryByRole('button', { name: /guardar datos/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /reintentar/i }));
    await waitFor(() => expect(screen.getByLabelText('Nombres')).toHaveValue('Ana María'));
  });
});

describe('perfil del administrador: guardar', () => {
  it('manda a la API nombres, apellidos y teléfono tal como se escribieron', async () => {
    await abrir();
    escribir('Apellidos', '  De la Cruz ');
    escribir('Teléfono', '');
    guardar();

    await waitFor(() => expect(mocks.actualizarPerfil).toHaveBeenCalledWith({
      nombres: 'Ana María',
      apellidos: 'De la Cruz',
      email: 'admin@ejemplo.com',
      telefono: '',
      passwordActual: undefined,
    }));
    expect(await screen.findByText('Guardado')).toBeInTheDocument();
  });

  it('con un correo que solo cambia en mayúsculas no pide ni envía la contraseña', async () => {
    await abrir();
    escribir('Correo', 'Admin@Ejemplo.com');

    expect(screen.queryByLabelText(CLAVE_PARA_CORREO)).not.toBeInTheDocument();
    guardar();

    await waitFor(() => expect(mocks.actualizarPerfil).toHaveBeenCalled());
    expect(mocks.actualizarPerfil.mock.calls[0][0].passwordActual).toBeUndefined();
  });

  it('al cambiar el correo pide la contraseña, la envía y no la guarda en el navegador', async () => {
    await abrir();
    escribir('Correo', 'nuevo@ejemplo.com');
    escribir(CLAVE_PARA_CORREO, 'ClaveDePrueba1!');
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
    await abrir();
    escribir('Correo', 'nuevo@ejemplo.com');
    escribir(CLAVE_PARA_CORREO, 'mala');
    guardar();

    expect(await screen.findByRole('alert')).toHaveTextContent('La contraseña actual no es correcta.');
    expect(mocks.cerrarSesionServidor).not.toHaveBeenCalled();
  });
});

describe('perfil del administrador: cambiar contraseña', () => {
  const formulario = () => within(screen.getByRole('form', { name: 'Cambiar contraseña' }));
  const llenar = (actual, nueva, repetida) => {
    fireEvent.change(formulario().getByLabelText('Contraseña actual'), { target: { value: actual } });
    fireEvent.change(formulario().getByLabelText('Nueva contraseña'), { target: { value: nueva } });
    fireEvent.change(formulario().getByLabelText('Repite la nueva contraseña'), { target: { value: repetida } });
    fireEvent.click(formulario().getByRole('button', { name: 'Cambiar contraseña' }));
  };

  it('la cambia en la API, conserva la sesión nueva y vacía los campos', async () => {
    await abrir();
    llenar('ClaveVieja1', 'ClaveNueva1', 'ClaveNueva1');

    expect(await formulario().findByRole('status')).toHaveTextContent('Contraseña cambiada');
    expect(mocks.cambiarPassword).toHaveBeenCalledWith({ passwordActual: 'ClaveVieja1', passwordNueva: 'ClaveNueva1' });
    expect(mocks.setSession).toHaveBeenCalledWith(expect.objectContaining({ email: 'admin@ejemplo.com' }));
    expect(formulario().getByLabelText('Nueva contraseña')).toHaveValue('');
    expect(JSON.stringify(window.localStorage)).not.toContain('ClaveNueva1');
  });

  it('no la envía si las nuevas no coinciden', async () => {
    await abrir();
    llenar('ClaveVieja1', 'ClaveNueva1', 'ClaveNueva2');

    expect(formulario().getByRole('alert')).toHaveTextContent('no coinciden');
    expect(mocks.cambiarPassword).not.toHaveBeenCalled();
  });

  it('marca la confirmación que no coincide y la limpia al escribir', async () => {
    await abrir();
    const repetida = () => formulario().getByLabelText('Repite la nueva contraseña');
    expect(repetida()).not.toHaveAttribute('aria-invalid', 'true');

    llenar('ClaveVieja1', 'ClaveNueva1', 'ClaveNueva2');
    expect(repetida()).toHaveAttribute('aria-invalid', 'true');
    expect(formulario().getByLabelText('Nueva contraseña')).not.toHaveAttribute('aria-invalid', 'true');

    fireEvent.change(repetida(), { target: { value: 'ClaveNueva1' } });
    expect(repetida()).not.toHaveAttribute('aria-invalid', 'true');
  });

  it('muestra el motivo cuando la API la rechaza', async () => {
    mocks.cambiarPassword.mockRejectedValue(new Error('La contraseña actual no es correcta.'));
    await abrir();
    llenar('mala', 'ClaveNueva1', 'ClaveNueva1');

    expect(await formulario().findByRole('alert')).toHaveTextContent('La contraseña actual no es correcta.');
    expect(mocks.setSession).not.toHaveBeenCalled();
  });
});

describe('perfil del administrador: sucursal que filtra los reportes', () => {
  const selector = () => screen.getByLabelText('Sucursal que se muestra');

  it('elige una sucursal y permite volver a todas', async () => {
    await abrir();
    await within(selector()).findByRole('option', { name: 'Norte' });
    expect(selector()).toHaveValue('');

    fireEvent.change(selector(), { target: { value: 'suc-2' } });
    expect(window.localStorage.getItem('global_sucursal_id')).toBe('suc-2');

    fireEvent.change(selector(), { target: { value: '' } });
    expect(window.localStorage.getItem('global_sucursal_id')).toBeNull();
  });

  it('avisa si la sucursal guardada ya no está en la lista, en vez de mostrar «Todas»', async () => {
    window.localStorage.setItem('global_sucursal_id', 'suc-vieja');
    await abrir();
    await within(selector()).findByRole('option', { name: 'Norte' });

    expect(selector()).toHaveValue('suc-vieja');
    expect(within(selector()).getByRole('option', { name: /ya no está/i })).toBeInTheDocument();
  });

  it('si no se pueden cargar lo dice y deja volver a todas', async () => {
    window.localStorage.setItem('global_sucursal_id', 'suc-1');
    mocks.listarSucursales.mockRejectedValue(new Error('sin red'));
    await abrir();

    expect(await screen.findByText(/no se pudieron cargar las sucursales/i)).toBeInTheDocument();
    fireEvent.change(selector(), { target: { value: '' } });
    expect(window.localStorage.getItem('global_sucursal_id')).toBeNull();
  });
});
