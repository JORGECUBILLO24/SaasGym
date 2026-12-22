import { useState } from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import DialogoConfirmar from './DialogoConfirmar';

const Pantalla = ({ alConfirmar, quitarBoton = false, ...resto }) => {
  const [abierto, setAbierto] = useState(false);
  const [hecho, setHecho] = useState(false);
  return (
    <main tabIndex={-1}>
      {!(quitarBoton && hecho) && <button type="button" onClick={() => setAbierto(true)}>Abrir</button>}
      <button type="button">Otro botón de la página</button>
      {abierto && (
        <DialogoConfirmar
          titulo="¿Ocultar la cuenta?"
          mensaje="Dejará de verse en la app."
          textoConfirmar="Ocultar"
          onCancelar={() => setAbierto(false)}
          onConfirmar={async (texto) => {
            await alConfirmar(texto);
            setHecho(true);
            setAbierto(false);
          }}
          {...resto}
        />
      )}
    </main>
  );
};

const abrir = () => {
  const boton = screen.getByRole('button', { name: 'Abrir' });
  boton.focus();
  fireEvent.click(boton);
  return screen.getByRole('dialog', { name: '¿Ocultar la cuenta?' });
};

describe('diálogo de confirmación propio', () => {
  it('se anuncia con su título y su mensaje, y el foco entra en Cancelar', () => {
    render(<Pantalla alConfirmar={vi.fn()} />);
    const dialogo = abrir();

    expect(dialogo).toHaveAttribute('aria-modal', 'true');
    expect(dialogo).toHaveAccessibleDescription('Dejará de verse en la app.');
    expect(screen.getByRole('button', { name: 'Cancelar' })).toHaveFocus();
  });

  it('Tab no sale del diálogo, ni hacia adelante ni hacia atrás', () => {
    render(<Pantalla alConfirmar={vi.fn()} />);
    abrir();
    const cancelar = screen.getByRole('button', { name: 'Cancelar' });
    const confirmar = screen.getByRole('button', { name: 'Ocultar' });

    confirmar.focus();
    fireEvent.keyDown(confirmar, { key: 'Tab' });
    expect(cancelar).toHaveFocus();
    fireEvent.keyDown(cancelar, { key: 'Tab', shiftKey: true });
    expect(confirmar).toHaveFocus();

    screen.getByRole('button', { name: 'Otro botón de la página' }).focus();
    fireEvent.keyDown(document.activeElement, { key: 'Tab' });
    expect(cancelar).toHaveFocus();
  });

  it('Escape cierra sin confirmar y devuelve el foco al botón que lo abrió', () => {
    const alConfirmar = vi.fn();
    render(<Pantalla alConfirmar={alConfirmar} />);
    abrir();

    fireEvent.keyDown(window, { key: 'Escape' });

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Abrir' })).toHaveFocus();
    expect(alConfirmar).not.toHaveBeenCalled();
  });

  it('dos toques seguidos envían una sola vez, y mientras envía no se puede cerrar', async () => {
    let terminar;
    const alConfirmar = vi.fn(() => new Promise((resolver) => { terminar = resolver; }));
    render(<Pantalla alConfirmar={alConfirmar} />);
    abrir();
    const confirmar = screen.getByRole('button', { name: 'Ocultar' });

    act(() => { confirmar.click(); confirmar.click(); });
    expect(alConfirmar).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled();
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(screen.getByRole('dialog')).toBeInTheDocument();

    await act(async () => terminar());
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Abrir' })).toHaveFocus();
  });

  it('si la API falla lo dice dentro del diálogo y deja reintentar', async () => {
    const alConfirmar = vi.fn().mockRejectedValueOnce(new Error('No se pudo ocultar.')).mockResolvedValueOnce();
    render(<Pantalla alConfirmar={alConfirmar} />);
    abrir();

    fireEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo ocultar.');

    fireEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('si el botón que lo abrió ya no existe, el foco va al contenido y no se pierde', async () => {
    render(<Pantalla alConfirmar={vi.fn().mockResolvedValue()} quitarBoton />);
    abrir();

    fireEvent.click(screen.getByRole('button', { name: 'Ocultar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(screen.getByRole('main')).toHaveFocus();
  });

  it('con un campo, pide el texto con su etiqueta y no envía si falta', async () => {
    const alConfirmar = vi.fn().mockResolvedValue();
    render(<Pantalla alConfirmar={alConfirmar} campo={{ etiqueta: 'Motivo', valorInicial: 'No llegó', minLength: 3, maxLength: 255 }} />);
    abrir();
    const campo = screen.getByLabelText('Motivo');

    expect(campo).toHaveFocus();
    expect(campo).toHaveValue('No llegó');

    fireEvent.change(campo, { target: { value: '  a ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    expect(alConfirmar).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('Escribe al menos 3 letras.');
    expect(campo).toHaveFocus();

    fireEvent.change(campo, { target: { value: '  Monto distinto ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    await waitFor(() => expect(alConfirmar).toHaveBeenCalledWith('Monto distinto'));
  });
});
