import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import MensajesGlobales from './MensajesGlobales';
import Sucursales from './Sucursales';
import Usuarios from './Usuarios';

vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => nombre,
  notificacionesApi: { listarGlobales: vi.fn(() => Promise.resolve([{ id: 'm1', titulo: 'Aviso', mensaje: 'Texto', tipo: 'Promocion', fechaCreacion: '2026-12-01T10:00:00' }])) },
  sucursalesApi: { listar: vi.fn(() => Promise.resolve([{ id: 's1', nombre: 'Central', estado: 'Próximamente', capacidad: 80 }])) },
  puestosApi: { listar: () => Promise.resolve({ puestos: [], permisos: [] }) },
  personalApi: { listar: vi.fn(() => Promise.resolve([])) },
  usuariosApi: {},
}));

const abrir = async (nombre) => {
  const boton = screen.getByRole('button', { name: nombre });
  await waitFor(() => expect(boton).toBeEnabled());
  fireEvent.click(boton);
};

describe('cada campo se encuentra por su etiqueta', () => {
  it('mensajes globales, y las categorías se leen con tilde sin cambiar su valor', async () => {
    render(<MensajesGlobales />);
    await screen.findByText('Aviso');
    expect(screen.queryByText('Promocion')).not.toBeInTheDocument();
    await abrir('Nuevo mensaje');
    expect(screen.getByLabelText('Asunto')).toBeRequired();
    expect(screen.getByLabelText('Mensaje')).toBeRequired();
    const categoria = screen.getByLabelText('Categoría');
    expect([...categoria.options].map((o) => [o.value, o.text])).toEqual([
      ['General', 'General'], ['Promocion', 'Promoción'], ['Pagos', 'Pagos'], ['Membresias', 'Membresías'], ['Emergencia', 'Emergencia'],
    ]);
  });

  it('sucursales, con el estado en su color', async () => {
    render(<Sucursales />);
    expect(await screen.findByText('Próximamente')).toHaveClass('text-aviso');
    await abrir('Nueva sucursal');
    ['Nombre de la sucursal', 'Dirección / Ubicación', /^Teléfono de contacto/, 'Capacidad máxima (aforo)', 'Estado inicial']
      .forEach((etiqueta) => expect(screen.getByLabelText(etiqueta)).toHaveAttribute('name'));
  });

  it('personal', async () => {
    render(<Usuarios />);
    await screen.findByText('Todavía no hay personal registrado');
    await abrir('Registrar a la primera persona');
    ['Nombres del empleado', 'Apellidos', 'Correo electrónico (usuario)', /^Teléfono/, 'Rol en el sistema', 'Contraseña de acceso', 'Sucursal asignada']
      .forEach((etiqueta) => expect(screen.getByLabelText(etiqueta)).toHaveAttribute('name'));
  });
});
