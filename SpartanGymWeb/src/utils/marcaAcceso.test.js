import { renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useMarcaAcceso } from './marcaAcceso';
import { textoSobre } from './marcaGimnasio';

const fetchMock = vi.fn();
const responder = (cuerpo, status = 200) => fetchMock.mockImplementation(async () => new Response(JSON.stringify(cuerpo), {
  status, headers: { 'Content-Type': 'application/json' },
}));

describe('marca de las pantallas de acceso', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.stubGlobal('fetch', fetchMock);
  });

  it('sin gimnasio es la del producto y no pide nada', () => {
    fetchMock.mockClear();
    const { result } = renderHook(() => useMarcaAcceso(''));
    expect(result.current).toMatchObject({ nombre: 'SaasGym', esProducto: true });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('con gimnasio es la suya, sin guardarla en el navegador', async () => {
    responder({ gymName: 'Iron Norte', accentColor: '#facc15' });
    const { result } = renderHook(() => useMarcaAcceso('iron-norte'));
    await waitFor(() => expect(result.current.nombre).toBe('Iron Norte'));
    expect(result.current.estilo['--accent-sobre']).toBe('#000000');
    expect(localStorage.getItem('saasgym_gym_slug')).toBeNull();
  });

  it('si el servidor no responde y no hay nada guardado, queda la del producto', async () => {
    localStorage.setItem('saasgym_gym_slug', 'iron-norte');
    responder({}, 503);
    const { result } = renderHook(() => useMarcaAcceso('iron-norte'));
    await waitFor(() => expect(result.current.estado).toBe('activando'));
    expect(result.current).toMatchObject({ nombre: 'SaasGym', esProducto: true });
  });

  it.each([['#ffffff', '#000000'], ['#facc15', '#000000'], ['#1e1b4b', '#ffffff'], ['#1f5cb8', '#ffffff']])('sobre %s se lee %s', (fondo, texto) => {
    expect(textoSobre(fondo)).toBe(texto);
  });
});
