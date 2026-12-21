import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ESPERA_MAXIMA_MS,
  INTERVALO_REINTENTO_MS,
  esErrorDeArranque,
  esperarApi,
  reiniciarEstadoDespertar,
  useDespertarApi,
} from './despertarApi';

const fetchMock = vi.fn();
const sano = () => new Response('{"estado":"ok"}', { status: 200 });
const dormida = () => new Response('', { status: 503 });

beforeEach(() => {
  vi.useFakeTimers();
  fetchMock.mockReset();
  vi.stubGlobal('fetch', fetchMock);
  reiniciarEstadoDespertar();
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe('esErrorDeArranque', () => {
  it('error de red y 502/503/504 son arranque; el resto no', () => {
    expect(esErrorDeArranque(new TypeError('Failed to fetch'))).toBe(true);
    expect(esErrorDeArranque({ status: 502 })).toBe(true);
    expect(esErrorDeArranque({ status: 503 })).toBe(true);
    expect(esErrorDeArranque({ status: 504 })).toBe(true);
    expect(esErrorDeArranque({ status: 400 })).toBe(false);
    expect(esErrorDeArranque({ status: 401 })).toBe(false);
    expect(esErrorDeArranque({ status: 500 })).toBe(false);
  });
});

describe('esperarApi', () => {
  it('reintenta cada 10 s hasta que la API responde, llamando directo a /api/salud', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce(dormida())
      .mockResolvedValue(sano());

    const resultado = esperarApi('https://api.ejemplo.test', () => false);
    await vi.advanceTimersByTimeAsync(INTERVALO_REINTENTO_MS * 2);

    expect(await resultado).toBe(true);
    expect(fetchMock).toHaveBeenCalledTimes(3);
    expect(fetchMock.mock.calls[0][0]).toBe('https://api.ejemplo.test/api/salud');
  });

  it('se rinde a los 5 minutos y devuelve false', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    const resultado = esperarApi('https://api.ejemplo.test', () => false);
    await vi.advanceTimersByTimeAsync(ESPERA_MAXIMA_MS + INTERVALO_REINTENTO_MS);

    expect(await resultado).toBe(false);
    expect(fetchMock.mock.calls.length).toBeLessThanOrEqual(ESPERA_MAXIMA_MS / INTERVALO_REINTENTO_MS + 1);
  });
});

describe('useDespertarApi', () => {
  it('sin VITE_API_DIRECTA_URL no hace nada ni bloquea', () => {
    const { result } = renderHook(() => useDespertarApi());

    expect(result.current.activando).toBe(false);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('activando hasta que la API responde; entonces recarga las imágenes rotas', async () => {
    vi.stubEnv('VITE_API_DIRECTA_URL', 'https://api.ejemplo.test/');
    fetchMock.mockResolvedValueOnce(dormida()).mockResolvedValue(sano());
    const rota = document.createElement('img');
    rota.setAttribute('src', 'http://localhost/imagenes/x.webp');
    Object.defineProperty(rota, 'complete', { value: true });
    Object.defineProperty(rota, 'naturalWidth', { value: 0 });
    const asignar = vi.fn();
    Object.defineProperty(rota, 'src', { get: () => 'http://localhost/imagenes/x.webp', set: asignar });
    document.body.appendChild(rota);

    const { result } = renderHook(() => useDespertarApi());
    expect(result.current.activando).toBe(true);

    await act(async () => { await vi.advanceTimersByTimeAsync(INTERVALO_REINTENTO_MS); });

    expect(result.current.activando).toBe(false);
    expect(asignar).toHaveBeenCalledWith('http://localhost/imagenes/x.webp');
    rota.remove();
  });
});
