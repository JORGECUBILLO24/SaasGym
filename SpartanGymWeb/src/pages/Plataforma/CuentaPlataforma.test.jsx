import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CuentaPlataforma from './CuentaPlataforma';

const mocks = vi.hoisted(() => ({ segundoFactor: vi.fn(), iniciarSegundoFactor: vi.fn(), activarSegundoFactor: vi.fn(), desactivarSegundoFactor: vi.fn() }));
vi.mock('../../services/api', () => ({ plataformaApi: mocks, authStorage: { getUser: () => ({ email: 'p@ejemplo.test' }) } }));
vi.mock('qrcode', () => ({ default: { toDataURL: async () => 'data:image/png;base64,AA' } }));

const escribir = (etiqueta, value) => fireEvent.change(screen.getByLabelText(etiqueta), { target: { value } });
const pulsar = (name) => fireEvent.click(screen.getByRole('button', { name }));

describe('la cuenta de la plataforma', () => {
  beforeEach(() => vi.resetAllMocks());

  it('activa el código en dos pasos y enseña los de respaldo una vez', async () => {
    mocks.segundoFactor.mockResolvedValue({ activo: false, codigosRestantes: 0 });
    render(<CuentaPlataforma />);
    fireEvent.click(await screen.findByRole('button', { name: 'Activar' }));

    mocks.iniciarSegundoFactor.mockResolvedValue({ secreto: 'ABCD2345', uri: 'otpauth://totp/x' });
    escribir('Tu contraseña', 'clave');
    pulsar('Continuar');
    expect(await screen.findByRole('img', { name: /QR/ })).toBeInTheDocument();
    expect(screen.getByText('ABCD 2345')).toBeInTheDocument();
    expect(mocks.iniciarSegundoFactor).toHaveBeenCalledWith('clave');

    mocks.activarSegundoFactor.mockResolvedValue({ codigos: ['abcde-12345', 'fghij-67890'] });
    escribir('Código de 6 dígitos', '123456');
    mocks.segundoFactor.mockResolvedValue({ activo: true, codigosRestantes: 2 });
    pulsar('Activar el código');
    expect(await screen.findByText('abcde-12345')).toBeInTheDocument();
    pulsar('Listo');
    expect(await screen.findByText(/Te quedan 2 códigos de respaldo/)).toBeInTheDocument();
    expect(screen.queryByText('abcde-12345')).not.toBeInTheDocument();
  });

  it('para desactivarlo pide la contraseña y un código', async () => {
    mocks.segundoFactor.mockResolvedValue({ activo: true, codigosRestantes: 8 });
    render(<CuentaPlataforma />);
    fireEvent.click(await screen.findByRole('button', { name: 'Desactivar' }));
    mocks.desactivarSegundoFactor.mockRejectedValueOnce(Object.assign(new Error('Ese código no es correcto.'), { status: 403 }));
    escribir('Tu contraseña', 'clave');
    escribir('Código de tu aplicación o de respaldo', '111111');
    pulsar('Sí, desactivar');
    expect(await screen.findByRole('alert')).toHaveTextContent('Ese código no es correcto.');
    expect(mocks.desactivarSegundoFactor).toHaveBeenCalledWith('clave', '111111');
  });
});
