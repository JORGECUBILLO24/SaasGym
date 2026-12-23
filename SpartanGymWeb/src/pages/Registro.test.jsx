import { act, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Registro from './Registro';

const mocks = vi.hoisted(() => ({ registerSocio: vi.fn(), listarDisponibles: vi.fn(), setGymSlug: vi.fn(), conocido: '' }));

vi.mock('../services/api', () => ({
  authApi: { registerSocio: mocks.registerSocio, reenviarCodigo: vi.fn(), verificarCorreo: vi.fn(), logout: vi.fn() },
  authStorage: { getGymSlugConocido: () => mocks.conocido, setGymSlug: mocks.setGymSlug, clear: vi.fn() },
  sucursalesApi: { listarDisponibles: mocks.listarDisponibles },
}));
vi.mock('../utils/marcaAcceso', () => {
  const marca = { nombre: 'Iron Norte', logo: '', esProducto: false, estado: 'lista', estilo: {} };
  return { useMarcaAcceso: () => marca };
});

const DOS = [{ id: 's1', nombre: 'Central' }, { id: 's2', nombre: 'Norte' }];
const falla = (mensaje, status) => Object.assign(new Error(mensaje), { status });
const escribir = (etiqueta, valor) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value: valor } });
const enviar = () => act(async () => { fireEvent.submit(document.querySelector('form')); });
const invalidos = () => [...document.querySelectorAll('[aria-invalid="true"]')].map(({ id }) => id);

/** Los nombres de la barra de avance; el paso actual lleva un asterisco. */
const avance = () => [...document.querySelectorAll('.acceso-avance li')].map((paso) => paso.textContent + (paso.getAttribute('aria-current') === 'step' ? '*' : ''));

const abrir = async (ruta = '/registro?gimnasio=iron-norte') => {
  await act(async () => { render(<MemoryRouter initialEntries={[ruta]}><Registro /></MemoryRouter>); });
};
const pasarDatos = async () => {
  escribir('Nombres', 'Ana');
  escribir('Apellidos', 'López');
  await enviar();
};
const pasarCuenta = async () => {
  escribir('Correo electrónico', 'ana@ejemplo.test');
  escribir('Contraseña', 'una-clave-larga');
  await enviar();
};

describe('registro por pasos', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.conocido = '';
    mocks.listarDisponibles.mockResolvedValue(DOS);
    mocks.registerSocio.mockResolvedValue({ verificacionPendiente: true });
  });

  it('manda a la API lo mismo de siempre, en el gimnasio del enlace', async () => {
    await abrir();
    expect(mocks.listarDisponibles).toHaveBeenCalledWith('iron-norte');
    expect(screen.getByText('Paso 1 de 3')).toBeInTheDocument();
    expect(avance()).toEqual(['Tus datos*', 'Sucursal', 'Tu cuenta']);
    const foto = document.querySelector('.acceso-foto').src;
    await pasarDatos();
    expect(avance()).toEqual(['Tus datos', 'Sucursal*', 'Tu cuenta']);
    expect(document.querySelector('.acceso-foto').src).not.toBe(foto);
    fireEvent.click(screen.getByLabelText('Norte'));
    await enviar();
    await pasarCuenta();
    expect(mocks.registerSocio).toHaveBeenCalledWith({
      nombres: 'Ana', apellidos: 'López', email: 'ana@ejemplo.test', telefono: '', password: 'una-clave-larga', sucursalId: 's2',
    });
    expect(mocks.setGymSlug).toHaveBeenCalledWith('iron-norte');
    expect(await screen.findByLabelText('Código de verificación')).toBeInTheDocument();
  });

  it('con una sola sucursal no la pregunta', async () => {
    mocks.listarDisponibles.mockResolvedValue([DOS[0]]);
    await abrir();
    await pasarDatos();
    expect(screen.getByText('Paso 2 de 2')).toBeInTheDocument();
    expect(avance()).toEqual(['Tus datos', 'Tu cuenta*']);
    await pasarCuenta();
    expect(mocks.registerSocio.mock.calls[0][0].sucursalId).toBe('s1');
  });

  it('dice junto a cada campo qué falta y no avanza', async () => {
    await abrir();
    escribir(/^Teléfono/, '12');
    await enviar();
    expect(invalidos()).toEqual(['registro-nombres', 'registro-apellidos', 'registro-telefono']);
    expect(screen.getByText('Escribe tus nombres.')).toBeInTheDocument();
    escribir('Nombres', 'Ana');
    expect(invalidos()).toEqual(['registro-apellidos', 'registro-telefono']);
  });

  it('al volver atrás conserva lo escrito', async () => {
    await abrir();
    await pasarDatos();
    fireEvent.click(screen.getByRole('button', { name: 'Atrás' }));
    expect(screen.getByLabelText('Nombres')).toHaveValue('Ana');
  });

  it('los requisitos de la contraseña se marcan al escribir', async () => {
    mocks.listarDisponibles.mockResolvedValue([DOS[0]]);
    await abrir();
    await pasarDatos();
    const requisito = () => screen.getByText(/Al menos 8 caracteres/);
    expect(requisito()).toHaveTextContent('falta');
    escribir('Contraseña', 'una-clave');
    expect(requisito()).toHaveTextContent('listo');
  });

  it('si la API rechaza un dato, el mensaje va en su campo', async () => {
    mocks.listarDisponibles.mockResolvedValue([DOS[0]]);
    mocks.registerSocio.mockRejectedValue(falla('Esa contraseña es de las más usadas y fácil de adivinar. Elige otra.', 400));
    await abrir();
    await pasarDatos();
    await pasarCuenta();
    expect(invalidos()).toEqual(['registro-password']);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('sin gimnasio conocido lo pregunta, y dice si el código no existe', async () => {
    mocks.listarDisponibles.mockRejectedValue(falla('No existe', 404));
    await abrir('/registro');
    expect(mocks.listarDisponibles).not.toHaveBeenCalled();
    escribir('Código del gimnasio', 'nada');
    await enviar();
    expect(screen.getByText('No encontramos un gimnasio con ese código.')).toBeInTheDocument();
    mocks.listarDisponibles.mockResolvedValue(DOS);
    escribir('Código del gimnasio', 'Iron-Norte');
    await enviar();
    expect(mocks.listarDisponibles).toHaveBeenLastCalledWith('iron-norte');
    expect(screen.getByText('Paso 1 de 3')).toBeInTheDocument();
  });

  it('mientras el servidor arranca lo avisa', async () => {
    mocks.listarDisponibles.mockRejectedValue(falla('', 503));
    await abrir();
    expect(screen.getByRole('status')).toHaveTextContent('El servidor se está activando');
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled();
  });

  it('si el gimnasio está suspendido lo dice, sin ofrecer un reintento que no sirve', async () => {
    mocks.listarDisponibles.mockRejectedValue(falla('El gimnasio no está disponible en este momento.', 403));
    await abrir();
    expect(await screen.findByRole('alert')).toHaveTextContent('El gimnasio no está disponible en este momento.');
    expect(screen.queryByRole('button', { name: 'Reintentar' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled();
  });
});
