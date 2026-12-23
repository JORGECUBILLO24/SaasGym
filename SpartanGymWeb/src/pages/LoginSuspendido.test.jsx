import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import Login from './Login';

vi.mock('../utils/marcaAcceso', () => {
  const marca = { nombre: 'SaasGym', logo: '', esProducto: true, estado: 'no-disponible', estilo: {} };
  return { useMarcaAcceso: () => marca, MARCA_PRODUCTO: marca };
});

describe('entrar a un gimnasio suspendido', () => {
  it('lo dice en el código del gimnasio antes de pedir la contraseña', () => {
    localStorage.setItem('saasgym_gym_slug', 'iron-norte');
    render(
      <MemoryRouter initialEntries={['/login']}>
        <Routes><Route path="/login" element={<Login />} /></Routes>
      </MemoryRouter>,
    );

    expect(screen.getByText('Este gimnasio no está disponible por ahora. Habla con tu gimnasio.')).toBeInTheDocument();
    expect(screen.getByLabelText('Código del gimnasio')).toHaveValue('iron-norte');
  });
});
