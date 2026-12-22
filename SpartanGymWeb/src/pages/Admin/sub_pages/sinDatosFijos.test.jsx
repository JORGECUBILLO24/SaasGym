import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import MensajesGlobales from './MensajesGlobales';
import Rutinas from './Rutinas';
import Sucursales from './Sucursales';
import Usuarios from './Usuarios';

const mocks = vi.hoisted(() => ({
  crearGlobal: vi.fn(), listarGlobales: vi.fn(), crearSucursal: vi.fn(), crearRutina: vi.fn(), crearRutinaGlobal: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => nombre,
  notificacionesApi: { listarGlobales: mocks.listarGlobales, crearGlobal: mocks.crearGlobal },
  sucursalesApi: { listar: vi.fn(() => Promise.resolve([{ id: 's1', nombre: 'Central', estado: 'Operativa', capacidad: 80 }])), crear: mocks.crearSucursal },
  personalApi: {
    listar: vi.fn(() => Promise.resolve([
      { id: 'p1', nombres: 'Luis', apellidos: 'Demo', email: 'luis@ejemplo.com', rol: 'ROLE_ENTRENADOR', activo: true },
      { id: 'p2', nombres: 'Ana', apellidos: 'Demo', email: 'ana@ejemplo.com', rol: 'ROLE_ADMIN', activo: true },
    ])),
  },
  usuariosApi: {},
  sociosApi: { listar: vi.fn(() => Promise.resolve([{ id: 'c1', nombres: 'Socio', apellidos: 'Demo', email: 'socio@ejemplo.com' }])) },
  catalogoApi: { ejercicios: vi.fn(() => Promise.resolve([{ id: 1, nombre: 'Sentadilla', tipo: 'Fuerza', grupoMuscular: { id: 1, nombre: 'Pierna' } }])) },
  rutinasApi: { listar: vi.fn(() => Promise.resolve([])), crear: mocks.crearRutina, crearGlobal: mocks.crearRutinaGlobal },
  urlArchivoApi: (ruta) => ruta,
}));

beforeEach(() => {
  vi.clearAllMocks();
  mocks.listarGlobales.mockResolvedValue([]);
  mocks.crearGlobal.mockResolvedValue({});
  mocks.crearSucursal.mockResolvedValue({});
  mocks.crearRutina.mockResolvedValue({});
  mocks.crearRutinaGlobal.mockResolvedValue({ rutinasCreadas: 3 });
});

describe('mensajes globales', () => {
  it('al publicar no afirma que se envió por correo', async () => {
    render(<MensajesGlobales />);
    fireEvent.change(screen.getByLabelText('Asunto'), { target: { value: 'Horario' } });
    fireEvent.change(screen.getByLabelText('Mensaje'), { target: { value: 'Texto inventado' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar global' }));

    expect(await screen.findByText('Mensaje publicado.')).toBeInTheDocument();
    expect(screen.queryByText(/enviado por correo/i)).not.toBeInTheDocument();
  });

  it('no muestra la audiencia ni el canal, que eran fijos', async () => {
    render(<MensajesGlobales />);
    await screen.findByText('Aún no hay mensajes enviados.');
    expect(screen.queryByText('Audiencia')).not.toBeInTheDocument();
    expect(screen.queryByText('Canal')).not.toBeInTheDocument();
  });
});

describe('sucursales', () => {
  it('la capacidad es el número que se escribe, sin barra ni sincronización fija, y se guarda', async () => {
    const { container } = render(<Sucursales />);
    await screen.findByText('Central');
    fireEvent.change(screen.getByLabelText('Capacidad máxima (aforo)'), { target: { value: '150' } });

    expect(within(screen.getByText('Capacidad Asignada').parentElement).getByText('150 Socios')).toBeInTheDocument();
    expect(container.querySelector('[class*="capacity-progress"]')).toBeNull();
    expect(screen.queryByText(/Sincronización de Turnos/i)).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Nombre de la sucursal'), { target: { value: 'Nueva' } });
    fireEvent.submit(screen.getByLabelText('Nombre de la sucursal').closest('form'));
    await waitFor(() => expect(mocks.crearSucursal).toHaveBeenCalledWith(expect.objectContaining({ nombre: 'Nueva', capacidad: 150 })));
  });
});

describe('personal', () => {
  it('no tiene la columna «Creado por», que la API no envía', async () => {
    render(<Usuarios />);
    await screen.findByText('Luis Demo');
    expect(screen.getAllByRole('columnheader').map((th) => th.textContent)).toEqual(['Usuario', 'Rol', 'Sucursal asignada', 'Estado', 'Acciones']);
    expect(screen.queryByText('Base de datos')).not.toBeInTheDocument();
  });
});

describe('rutinas', () => {
  const abrir = async () => {
    render(<Rutinas />);
    return screen.findByRole('button', { name: /Luis Demo/ });
  };

  it('el selector dice el rol en español', async () => {
    const selector = await abrir();
    expect(selector).toHaveTextContent('Luis Demo - Entrenador');
    fireEvent.click(selector);
    expect(screen.getByText('Ana Demo - Administrador')).toBeInTheDocument();
    expect(screen.queryByText(/ROLE_/)).not.toBeInTheDocument();
  });

  it.each([
    ['personal', 'Rutina personal asignada.', () => mocks.crearRutina],
    ['global', 'Rutina global asignada a 3 socios activos.', () => mocks.crearRutinaGlobal],
  ])('al asignar una rutina %s no afirma que se avisó por correo', async (alcance, texto, llamada) => {
    const selector = await abrir();
    fireEvent.click(screen.getByRole('button', { name: alcance === 'global' ? /^Global/ : /^Personal/ }));
    fireEvent.submit(selector.closest('form'));

    await waitFor(() => expect(llamada()).toHaveBeenCalled());
    expect(await screen.findByText(texto)).toBeInTheDocument();
    expect(screen.queryByText(/aviso por correo/i)).not.toBeInTheDocument();
  });
});
