import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useCallback, useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Lista } from './Estados';
import { useCarga } from '../../utils/useCarga';

const COLUMNAS = [{ id: 'nombre', titulo: 'Nombre', principal: true, celda: (f) => f.nombre }];

const Prueba = ({ pedir, filtro = '' }) => {
  const [datos, setDatos] = useState([]);
  const [texto, setTexto] = useState(filtro);
  const cargar = useCallback(async () => setDatos(await pedir()), [pedir]);
  const carga = useCarga(cargar);
  return (
    <>
      <button type="button" onClick={carga.recargar}>Recargar</button>
      <Lista carga={carga} nombre="cosas" etiqueta="Cosas" columnas={COLUMNAS} total={datos.length}
        filas={datos.filter((d) => d.nombre.includes(texto))} onQuitarFiltros={() => setTexto('')}
        vacio={{ icono: () => null, titulo: 'Todavía no hay cosas', detalle: 'Aquí van.', accion: <button type="button">Empezar</button> }} />
    </>
  );
};

const UNA = [{ id: 1, nombre: 'Primera' }];

describe('estados de una lista', () => {
  afterEach(() => vi.useRealTimers());

  it('mientras carga muestra la silueta, la anuncia y dice si tarda', async () => {
    vi.useFakeTimers();
    render(<Prueba pedir={() => new Promise(() => {})} />);
    const lista = screen.getByRole('region', { name: 'Lista de cosas' });
    expect(lista).toHaveAttribute('aria-busy', 'true');
    expect(screen.getByRole('status')).toHaveTextContent('Cargando cosas…');
    expect(screen.queryByRole('table')).not.toBeInTheDocument();   // la silueta no se lee
    await act(() => vi.advanceTimersByTime(6000));
    expect(screen.getByRole('status')).toHaveTextContent('Está tardando más de lo normal');
  });

  it('sin datos dice qué va ahí y cómo empezar', async () => {
    render(<Prueba pedir={vi.fn().mockResolvedValue([])} />);
    expect(await screen.findByText('Todavía no hay cosas')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Empezar' })).toBeInTheDocument();
  });

  it('si falla explica por qué, y al reintentar el foco no se pierde', async () => {
    const pedir = vi.fn().mockRejectedValueOnce(new TypeError('Failed to fetch')).mockResolvedValue(UNA);
    render(<Prueba pedir={pedir} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo llegar al servidor');
    expect(screen.queryByText(/Failed to fetch/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
    expect(screen.getByRole('region', { name: 'Lista de cosas' })).toHaveFocus();
    expect(await screen.findByText('Primera')).toBeInTheDocument();
    expect(pedir).toHaveBeenCalledTimes(2);
  });

  it('un fallo del servidor se distingue de la conexión', async () => {
    render(<Prueba pedir={vi.fn().mockRejectedValue(Object.assign(new Error('detalle interno'), { status: 500 }))} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('El servidor tuvo un problema');
  });

  it('recargar no quita lo que ya se ve', async () => {
    let responder;
    const pedir = vi.fn().mockResolvedValueOnce(UNA).mockImplementationOnce(() => new Promise((r) => { responder = r; }));
    render(<Prueba pedir={pedir} />);
    await screen.findByText('Primera');
    fireEvent.click(screen.getByRole('button', { name: 'Recargar' }));
    expect(screen.getByText('Primera')).toBeInTheDocument();
    responder([{ id: 2, nombre: 'Segunda' }]);
    await waitFor(() => expect(screen.getByText('Segunda')).toBeInTheDocument());
  });

  it('sin resultados ofrece quitar los filtros', async () => {
    render(<Prueba pedir={vi.fn().mockResolvedValue(UNA)} filtro="zzz" />);
    fireEvent.click(await screen.findByRole('button', { name: 'Quitar filtros' }));
    expect(screen.getByText('Primera')).toBeInTheDocument();
  });
});
