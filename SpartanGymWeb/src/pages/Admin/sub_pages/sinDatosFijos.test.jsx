import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import MensajesGlobales from './MensajesGlobales';
import Sucursales from './Sucursales';
import Usuarios from './Usuarios';

const mocks = vi.hoisted(() => ({
  crearGlobal: vi.fn(), listarGlobales: vi.fn(), crearSucursal: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => nombre,
  notificacionesApi: { listarGlobales: mocks.listarGlobales, crearGlobal: mocks.crearGlobal },
  sucursalesApi: { listar: vi.fn(() => Promise.resolve([{ id: 's1', nombre: 'Central', estado: 'Operativa', capacidad: 80 }])), crear: mocks.crearSucursal },
  puestosApi: { listar: () => Promise.resolve({ puestos: [], permisos: [] }) },
  personalApi: {
    listar: vi.fn(() => Promise.resolve([
      { id: 'p1', nombres: 'Luis', apellidos: 'Demo', email: 'luis@ejemplo.com', rol: 'ROLE_ENTRENADOR', activo: true },
      { id: 'p2', nombres: 'Ana', apellidos: 'Demo', email: 'ana@ejemplo.com', rol: 'ROLE_ADMIN', activo: true },
    ])),
  },
  usuariosApi: {},
}));

beforeEach(() => {
  vi.clearAllMocks();
  mocks.listarGlobales.mockResolvedValue([]);
  mocks.crearGlobal.mockResolvedValue({});
  mocks.crearSucursal.mockResolvedValue({});
});

describe('mensajes globales', () => {
  it('al publicar no afirma que se envió por correo', async () => {
    render(<MensajesGlobales />);
    fireEvent.click(await screen.findByRole('button', { name: 'Escribir el primer mensaje' }));
    fireEvent.change(screen.getByLabelText('Asunto'), { target: { value: 'Horario' } });
    fireEvent.change(screen.getByLabelText('Mensaje'), { target: { value: 'Texto inventado' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar a todos' }));

    expect(await screen.findByText('Mensaje publicado.')).toBeInTheDocument();
    expect(screen.queryByText(/enviado por correo/i)).not.toBeInTheDocument();
  });

  it('no muestra la audiencia ni el canal, que eran fijos', async () => {
    render(<MensajesGlobales />);
    await screen.findByText('Aún no hay mensajes enviados');
    expect(screen.queryByText('Audiencia')).not.toBeInTheDocument();
    expect(screen.queryByText('Canal')).not.toBeInTheDocument();
  });
});

describe('sucursales', () => {
  it('muestra solo los datos guardados y envía la capacidad como número', async () => {
    render(<Sucursales />);
    await screen.findByText('Central');
    expect(screen.queryByText(/Sincronización de Turnos/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Nueva sucursal' }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar sucursal' }));
    expect(screen.getByLabelText('Nombre de la sucursal')).toHaveAttribute('aria-invalid', 'true');
    expect(mocks.crearSucursal).not.toHaveBeenCalled();

    [['Nombre de la sucursal', 'Nueva'], ['Dirección / Ubicación', 'Calle inventada'], ['Capacidad máxima (aforo)', '150']]
      .forEach(([etiqueta, value]) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value } }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar sucursal' }));
    await waitFor(() => expect(mocks.crearSucursal).toHaveBeenCalledWith(expect.objectContaining({ nombre: 'Nueva', capacidad: 150 })));
    expect(await screen.findByText('Sucursal Nueva guardada.')).toBeInTheDocument();
  });
});

describe('personal', () => {
  it('no tiene la columna «Creado por», que la API no envía', async () => {
    render(<Usuarios />);
    await screen.findByText('Luis Demo');
    expect(screen.getAllByRole('columnheader').map((th) => th.textContent)).toEqual(['Usuario', 'Rol o puesto', 'Sucursal asignada', 'Estado', 'Acciones']);
    expect(screen.queryByText('Base de datos')).not.toBeInTheDocument();
  });
});
