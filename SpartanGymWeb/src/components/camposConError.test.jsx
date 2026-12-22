import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import DialogoConfirmar from './DialogoConfirmar';
import ValidarPedido from './ValidarPedido';
import VerificarCorreo from './VerificarCorreo';
import Inventario from '../pages/Admin/sub_pages/Inventario';
import Horario from '../pages/Admin/sub_pages/Horario';
import Login from '../pages/Login';

const mocks = vi.hoisted(() => ({
  verificarCorreo: vi.fn(), reenviarCodigo: vi.fn(), buscarPedido: vi.fn(), login: vi.fn(), productos: vi.fn(),
}));

vi.mock('../utils/logosApp', () => ({ useLogosApp: () => ({ principal: '', acceso: '', fondoLogin: '' }) }));
vi.mock('../utils/marcaAcceso', () => {
  const marca = { nombre: 'Iron Norte', logo: '', esProducto: false, estado: 'lista', estilo: {} };
  return { useMarcaAcceso: () => marca };
});
vi.mock('../services/api', async (original) => ({
  ...(await original()),
  authApi: { verificarCorreo: mocks.verificarCorreo, reenviarCodigo: mocks.reenviarCodigo, login: mocks.login },
  ventasApi: { buscarPedido: mocks.buscarPedido },
  inventarioApi: { listar: mocks.productos },
  sucursalesApi: { listar: () => Promise.resolve([{ id: 's1', nombre: 'Central' }]) },
  horarioApi: {
    consultar: () => Promise.resolve({
      general: { diasSemana: ['LU'], apertura: '21:00', cierre: '06:00', meses: [] }, dias: [],
    }),
  },
}));

const falla = (mensaje, status) => Object.assign(new Error(mensaje), { status });
const marcados = () => [...document.querySelectorAll('[aria-invalid="true"]')];

describe('el rojo marca solo el campo que falló', () => {
  beforeEach(() => vi.clearAllMocks());

  const escribirCodigo = async () => {
    fireEvent.change(screen.getByLabelText('Código de verificación'), { target: { value: '123456' } });
    await act(async () => { fireEvent.submit(document.querySelector('form')); });
  };

  it('código de correo: lo marca si la API lo rechaza, no si falló la conexión', async () => {
    render(<VerificarCorreo email="alguien@ejemplo.com" onVerificado={() => {}} onCancelar={() => {}} />);
    mocks.verificarCorreo.mockRejectedValueOnce(falla('El código no es correcto.', 400));
    await escribirCodigo();
    expect(marcados()).toEqual([screen.getByLabelText('Código de verificación')]);

    mocks.verificarCorreo.mockRejectedValueOnce(new Error('sin red'));
    await escribirCodigo();
    expect(screen.getByRole('alert')).toHaveTextContent('No se pudo conectar');
    expect(marcados()).toEqual([]);
  });

  it('diálogo con motivo: lo marca si está corto, no si falla la API', async () => {
    const confirmar = vi.fn().mockRejectedValue(new Error('No se pudo rechazar.'));
    render(<DialogoConfirmar titulo="Rechazar" campo={{ etiqueta: 'Motivo', minLength: 5 }} onCancelar={() => {}} onConfirmar={confirmar} />);
    const motivo = screen.getByLabelText('Motivo');
    fireEvent.change(motivo, { target: { value: 'no' } });
    fireEvent.submit(document.querySelector('form'));
    expect(marcados()).toEqual([motivo]);

    fireEvent.change(motivo, { target: { value: 'comprobante ilegible' } });
    await act(async () => { fireEvent.submit(document.querySelector('form')); });
    expect(screen.getByRole('alert')).toHaveTextContent('No se pudo rechazar.');
    expect(marcados()).toEqual([]);
  });

  it('pedido de la app: marca el código que no existe y el efectivo que no alcanza', async () => {
    render(<ValidarPedido formatearMonto={(monto) => `C$ ${monto}`} />);
    const codigo = screen.getByLabelText('Código del pedido');
    const buscar = async () => {
      fireEvent.change(codigo, { target: { value: 'P-123' } });
      await act(async () => { fireEvent.submit(document.querySelector('form')); });
    };
    mocks.buscarPedido.mockRejectedValueOnce(falla('No existe ese pedido.', 404));
    await buscar();
    expect(marcados()).toEqual([codigo]);

    mocks.buscarPedido.mockResolvedValueOnce({ codigoPedido: 'P-123', estado: 'Pendiente', metodoPago: 'Efectivo', total: 100, detalles: [] });
    await buscar();
    expect(marcados()).toEqual([]);
    const recibido = screen.getByLabelText(/Efectivo recibido/);
    fireEvent.change(recibido, { target: { value: '40' } });
    expect(marcados()).toEqual([recibido]);
    fireEvent.change(recibido, { target: { value: '100' } });
    expect(marcados()).toEqual([]);
  });

  it('ajuste de stock: marca la cantidad o el motivo que falta', async () => {
    mocks.productos.mockResolvedValue([{ id: 'p1', nombre: 'Agua', precio: 20, stock: 5, unidad: 'Unidad', categoria: 'Bebidas' }]);
    render(<Inventario />);
    fireEvent.change(await screen.findByPlaceholderText('Buscar producto o ID'), { target: { value: 'agua' } });
    fireEvent.click(await screen.findByRole('button', { name: /Editar.*Agua/ }));
    const cantidad = await screen.findByLabelText('Unidades a ajustar');
    const motivo = screen.getByLabelText('Motivo del ajuste');
    fireEvent.click(screen.getByRole('button', { name: '+ Sumar' }));
    expect(marcados()).toEqual([cantidad]);
    fireEvent.change(cantidad, { target: { value: '3' } });
    expect(marcados()).toEqual([]);
    fireEvent.click(screen.getByRole('button', { name: '+ Sumar' }));
    expect(marcados()).toEqual([motivo]);
  });

  it('horario: marca la hora de cierre cuando es anterior a la de apertura', async () => {
    render(<Horario />);
    const cambiar = screen.getByRole('button', { name: 'Cambiar horario general' });
    await waitFor(() => expect(cambiar).toBeEnabled());
    fireEvent.click(cambiar);
    expect(screen.getByLabelText('Hora de apertura')).toHaveTextContent('09:00 PM');
    expect(marcados()).toEqual([]);
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar horario' }));
    expect(marcados()).toEqual([screen.getByLabelText('Hora de cierre')]);
  });

  it('login: marca el rol que no coincide; con credenciales malas no culpa a ningún campo', async () => {
    localStorage.setItem('saasgym_gym_slug', 'iron-norte');
    render(<MemoryRouter><Login /></MemoryRouter>);
    fireEvent.change(screen.getByLabelText('Correo electrónico'), { target: { value: 'alguien@ejemplo.com' } });
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'una-clave' } });
    const rol = screen.getByLabelText(/^Rol/);
    fireEvent.change(rol, { target: { value: 'ROLE_ADMIN' } });
    mocks.login.mockResolvedValueOnce({ rol: 'ROLE_RECEPCIONISTA' });
    const entrar = () => act(async () => { fireEvent.submit(document.querySelector('form')); });
    await entrar();
    expect(marcados()).toEqual([rol]);
    mocks.login.mockRejectedValueOnce(falla('Credenciales incorrectas', 401));
    await entrar();
    expect(marcados()).toEqual([]);
  });
});
