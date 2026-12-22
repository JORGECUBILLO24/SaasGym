import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import EnlaceAcceso from './EnlaceAcceso';

const ENLACE = 'https://web.ejemplo.com/restablecer-contrasena?gimnasio=iron-norte&token=abc';

const conPortapapeles = (writeText) => {
  Object.defineProperty(navigator, 'clipboard', { configurable: true, value: writeText ? { writeText } : undefined });
};

describe('enlace de acceso', () => {
  afterEach(() => conPortapapeles(undefined));

  it('muestra el enlace, cuándo vence en hora de Nicaragua y que no se repite', () => {
    // 02:30 UTC del 22 son las 8:30 de la noche del 21 en Managua.
    render(<EnlaceAcceso enlace={ENLACE} vence="2026-12-22T02:30:00Z" />);
    expect(screen.getByLabelText('Enlace de acceso')).toHaveValue(ENLACE);
    expect(screen.getByText(/Se muestra una sola vez/)).toBeInTheDocument();
    expect(screen.getByText(/21.*dic.*8:30/i)).toBeInTheDocument();
  });

  it('«Copiar» lo pone en el portapapeles y lo confirma', async () => {
    const writeText = vi.fn().mockResolvedValue();
    conPortapapeles(writeText);
    render(<EnlaceAcceso enlace={ENLACE} vence="2026-12-22T02:30:00Z" />);
    fireEvent.click(screen.getByRole('button', { name: 'Copiar' }));
    expect(await screen.findByRole('button', { name: 'Copiado' })).toBeInTheDocument();
    expect(writeText).toHaveBeenCalledWith(ENLACE);
  });

  it.each([['rechaza', vi.fn().mockRejectedValue(new Error('no'))], ['no existe', undefined]])(
    'si el portapapeles %s, pide copiarlo a mano',
    async (_, writeText) => {
      conPortapapeles(writeText);
      render(<EnlaceAcceso enlace={ENLACE} vence="2026-12-22T02:30:00Z" />);
      fireEvent.click(screen.getByRole('button', { name: 'Copiar' }));
      expect(await screen.findByText(/cópialo a mano/i)).toBeInTheDocument();
    },
  );

  it('no lo guarda en el navegador', () => {
    render(<EnlaceAcceso enlace={ENLACE} vence="2026-12-22T02:30:00Z" />);
    expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain('token=abc');
  });
});
