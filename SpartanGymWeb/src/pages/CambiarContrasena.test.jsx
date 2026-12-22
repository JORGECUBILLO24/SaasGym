import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CambiarContrasena from './CambiarContrasena';

const mocks = vi.hoisted(() => ({ cambiarPassword: vi.fn(), usuario: null }));

vi.mock('../services/api', () => ({
  authApi: { cambiarPassword: mocks.cambiarPassword },
  authStorage: { getUser: () => mocks.usuario, setSession: vi.fn(), getGymSlugConocido: () => 'iron-norte' },
}));
vi.mock('../utils/marcaAcceso', () => {
  const marca = { nombre: 'Iron Norte', logo: '', esProducto: false, estado: 'lista', estilo: {} };
  return { useMarcaAcceso: () => marca, MARCA_PRODUCTO: { ...marca, nombre: 'SaasGym', esProducto: true } };
});

const cambiarComo = (rol) => {
  mocks.usuario = { id: '1', email: 'cuenta@ejemplo.com', rol };
  mocks.cambiarPassword.mockResolvedValue({ id: '1', email: 'cuenta@ejemplo.com', rol });
  render(
    <MemoryRouter initialEntries={['/cambiar-contrasena']}>
      <Routes>
        <Route path="/cambiar-contrasena" element={<CambiarContrasena />} />
        <Route path="/plataforma" element={<p>Panel de plataforma</p>} />
        <Route path="/admin" element={<p>Panel de administración</p>} />
      </Routes>
    </MemoryRouter>,
  );
};

const guardar = () => {
  fireEvent.change(document.getElementById('cambio-actual'), { target: { value: 'la-de-antes' } });
  fireEvent.change(document.getElementById('cambio-nueva'), { target: { value: 'una-nueva-1' } });
  fireEvent.change(document.getElementById('cambio-confirmacion'), { target: { value: 'una-nueva-1' } });
  fireEvent.click(screen.getByRole('button', { name: /Guardar/ }));
};

describe('cambio obligatorio de contraseña', () => {
  beforeEach(() => vi.clearAllMocks());

  it('la cuenta de plataforma sigue a /plataforma y no ve la marca de un gimnasio', async () => {
    cambiarComo('ROLE_SUPERADMIN');
    expect(screen.queryByText('Iron Norte')).not.toBeInTheDocument();
    expect(screen.queryByText(/administración/)).not.toBeInTheDocument();
    guardar();
    expect(await screen.findByText('Panel de plataforma')).toBeInTheDocument();
  });

  it('un administrador sigue a /admin con la marca de su gimnasio', async () => {
    cambiarComo('ROLE_ADMIN');
    expect(screen.getByText('Iron Norte')).toBeInTheDocument();
    guardar();
    expect(await screen.findByText('Panel de administración')).toBeInTheDocument();
  });

  it.each([
    ['las nuevas no coinciden', 'una-nueva-1', 'otra-nueva-2', 'cambio-confirmacion'],
    ['la nueva es igual a la actual', 'la-de-antes', 'la-de-antes', 'cambio-nueva'],
  ])('si %s marca solo el campo que falló, y se limpia al corregirlo', (_, nueva, confirmacion, idMalo) => {
    cambiarComo('ROLE_ADMIN');
    const campo = (id) => document.getElementById(id);
    fireEvent.change(campo('cambio-actual'), { target: { value: 'la-de-antes' } });
    fireEvent.change(campo('cambio-nueva'), { target: { value: nueva } });
    fireEvent.change(campo('cambio-confirmacion'), { target: { value: confirmacion } });
    fireEvent.click(screen.getByRole('button', { name: /Guardar/ }));

    const marcados = () => [...document.querySelectorAll('[aria-invalid="true"]')].map((nodo) => nodo.id);
    expect(marcados()).toEqual([idMalo]);
    fireEvent.change(campo(idMalo), { target: { value: 'corregida-3' } });
    expect(marcados()).toEqual([]);
  });

  it('un error de la API no culpa a ningún campo', async () => {
    cambiarComo('ROLE_ADMIN');
    mocks.cambiarPassword.mockRejectedValue(new Error('No se pudo.'));
    guardar();
    expect(await screen.findByText('No se pudo.')).toBeInTheDocument();
    expect(document.querySelector('[aria-invalid="true"]')).toBeNull();
  });
});
