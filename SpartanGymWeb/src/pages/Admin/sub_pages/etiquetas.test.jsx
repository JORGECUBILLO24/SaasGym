import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import MensajesGlobales from './MensajesGlobales';
import Sucursales from './Sucursales';
import Usuarios from './Usuarios';

vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => nombre,
  notificacionesApi: { listarGlobales: vi.fn(() => Promise.resolve([{ id: 'm1', titulo: 'Aviso', mensaje: 'Texto', tipo: 'Promocion', fechaCreacion: '2026-12-01T10:00:00' }])) },
  sucursalesApi: { listar: vi.fn(() => Promise.resolve([{ id: 's1', nombre: 'Central', estado: 'Próximamente', capacidad: 80 }])) },
  personalApi: { listar: vi.fn(() => Promise.resolve([])) },
  usuariosApi: {},
}));

describe('cada campo se encuentra por su etiqueta', () => {
  it('mensajes globales, y las categorías se leen con tilde sin cambiar su valor', async () => {
    render(<MensajesGlobales />);
    expect(screen.getByLabelText('Asunto')).toBeRequired();
    expect(screen.getByLabelText('Mensaje')).toBeRequired();
    const categoria = screen.getByLabelText('Categoría');
    expect([...categoria.options].map((o) => [o.value, o.text])).toEqual([
      ['General', 'General'], ['Promocion', 'Promoción'], ['Pagos', 'Pagos'], ['Membresias', 'Membresías'], ['Emergencia', 'Emergencia'],
    ]);
    await screen.findByText('Aviso');
    expect(screen.queryByText('Promocion')).not.toBeInTheDocument();
  });

  it('sucursales, con el estado en su color', async () => {
    render(<Sucursales />);
    ['Nombre de la sucursal', 'Dirección / Ubicación', 'Teléfono de contacto', 'Capacidad máxima (aforo)', 'Estado inicial']
      .forEach((etiqueta) => expect(screen.getByLabelText(etiqueta)).toHaveAttribute('name'));
    const proxima = (await screen.findAllByText('Próximamente')).find((nodo) => nodo.tagName !== 'OPTION');
    expect(proxima).toHaveClass('text-aviso');
  });

  it('personal', async () => {
    render(<Usuarios />);
    ['Nombres del empleado', 'Apellidos', 'Correo electrónico (usuario)', 'Teléfono', 'Rol en el sistema', 'Contraseña de acceso', 'Sucursal asignada']
      .forEach((etiqueta) => expect(screen.getByLabelText(etiqueta)).toHaveAttribute('name'));
    await screen.findByText('0 usuarios');
  });
});
