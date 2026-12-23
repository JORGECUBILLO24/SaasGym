import { act, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import RestablecerContrasena from './RestablecerContrasena';

const mocks = vi.hoisted(() => ({ restablecerPassword: vi.fn() }));

vi.mock('../services/api', () => ({ authApi: { restablecerPassword: mocks.restablecerPassword }, authStorage: { getGymSlugConocido: () => '' } }));
vi.mock('../utils/marcaAcceso', () => {
  const marca = { nombre: 'Iron Norte', logo: '', esProducto: false, estado: 'lista', estilo: {} };
  return { useMarcaAcceso: () => marca, MARCA_PRODUCTO: { ...marca, nombre: 'SaasGym', esProducto: true } };
});

const Destino = () => {
  const { pathname, search } = useLocation();
  return <p>{`Llegó a ${pathname}${search}`}</p>;
};

const abrir = (ruta) => render(
  <MemoryRouter initialEntries={[ruta]}>
    <Routes>
      <Route path="/restablecer-contrasena" element={<RestablecerContrasena />} />
      <Route path="/login" element={<Destino />} />
    </Routes>
  </MemoryRouter>,
);

const guardar = async () => {
  fireEvent.change(document.querySelectorAll('input')[0], { target: { value: 'una-nueva-1' } });
  fireEvent.change(document.querySelectorAll('input')[1], { target: { value: 'una-nueva-1' } });
  await act(async () => { fireEvent.click(screen.getByRole('button', { name: /Guardar nueva/ })); });
};

describe('restablecer la contraseña', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.clearAllMocks();
  });
  afterEach(() => vi.useRealTimers());

  it('termina en el login con el gimnasio del enlace ya puesto', async () => {
    mocks.restablecerPassword.mockResolvedValue({ mensaje: 'Listo' });
    abrir('/restablecer-contrasena?gimnasio=iron-norte&token=abc');
    await guardar();
    act(() => { vi.runAllTimers(); });
    expect(screen.getByText('Llegó a /login?gimnasio=iron-norte')).toBeInTheDocument();
  });

  it('sin gimnasio en el enlace va al login de siempre', async () => {
    mocks.restablecerPassword.mockResolvedValue({});
    abrir('/restablecer-contrasena?token=abc');
    await guardar();
    act(() => { vi.runAllTimers(); });
    expect(screen.getByText('Llegó a /login')).toBeInTheDocument();
  });

  it('si el enlace ya no sirve, pedir otro conserva el gimnasio', async () => {
    mocks.restablecerPassword.mockRejectedValue(new Error('El enlace venció.'));
    abrir('/restablecer-contrasena?gimnasio=iron-norte&token=abc');
    await guardar();
    expect(screen.getByRole('link', { name: 'Pedir un enlace nuevo' })).toHaveAttribute('href', '/login?gimnasio=iron-norte');
  });

  it.each([
    ['es corta', 'corta', 'corta', 0],
    ['no coincide', 'una-nueva-1', 'otra-nueva-2', 1],
  ])('si la contraseña %s marca solo el campo que falló', async (_, nueva, confirmacion, malo) => {
    abrir('/restablecer-contrasena?token=abc');
    const campos = document.querySelectorAll('input');
    fireEvent.change(campos[0], { target: { value: nueva } });
    fireEvent.change(campos[1], { target: { value: confirmacion } });
    await act(async () => { fireEvent.submit(document.querySelector('form')); });
    expect([...document.querySelectorAll('[aria-invalid="true"]')]).toEqual([campos[malo]]);
  });
});
