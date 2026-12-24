import { beforeEach, describe, expect, it, vi } from 'vitest';
import { crearEnvios } from './envios';

const fallo = (extra = {}) => Object.assign(new Error('sin respuesta'), extra);

describe('la clave de un envío', () => {
  beforeEach(() => sessionStorage.clear());

  it('sigue siendo la misma si la pantalla se vuelve a abrir, y es de esa pantalla', async () => {
    const llamada = vi.fn().mockRejectedValue(fallo());

    await expect(crearEnvios('pagos')('socio-1', llamada)).rejects.toThrow();
    await expect(crearEnvios('pagos')('socio-1', llamada)).rejects.toThrow();
    await expect(crearEnvios('rutinas')('socio-1', llamada)).rejects.toThrow();

    const [primera, alVolver, otraPantalla] = llamada.mock.calls.map(([clave]) => clave);
    expect(alVolver).toBe(primera);
    expect(otraPantalla).not.toBe(primera);
  });

  it('una vez guardado, volver a abrir la pantalla empieza otra', async () => {
    const llamada = vi.fn().mockResolvedValue('ok');

    await crearEnvios('pagos')('socio-1', llamada);
    await crearEnvios('pagos')('socio-1', llamada);

    expect(llamada.mock.calls[1][0]).not.toBe(llamada.mock.calls[0][0]);
  });

  it('es la misma mientras se reintenta y cambia cuando ya se guardó', async () => {
    const enviar = crearEnvios();
    const llamada = vi.fn().mockRejectedValueOnce(fallo()).mockResolvedValue('ok');

    await expect(enviar('socio-1', llamada)).rejects.toThrow('sin respuesta');
    await enviar('socio-1', llamada);
    await enviar('socio-1', llamada);

    const [primera, reintento, otraVenta] = llamada.mock.calls.map(([clave]) => clave);
    expect(primera).toMatch(/^[A-Za-z0-9_-]{8,80}$/);
    expect(reintento).toBe(primera);
    expect(otraVenta).not.toBe(primera);
  });

  it('cada asunto tiene la suya', async () => {
    const enviar = crearEnvios();
    const llamada = vi.fn().mockRejectedValue(fallo());

    await expect(enviar('socio-1', llamada)).rejects.toThrow();
    await expect(enviar('socio-2', llamada)).rejects.toThrow();
    await expect(enviar('socio-1', llamada)).rejects.toThrow();

    const [uno, dos, unoOtraVez] = llamada.mock.calls.map(([clave]) => clave);
    expect(dos).not.toBe(uno);
    expect(unoOtraVez).toBe(uno);
  });

  it('se renueva cuando la API avisa que ya se guardó con otros datos', async () => {
    const enviar = crearEnvios();
    const llamada = vi.fn().mockRejectedValue(fallo({ codigo: 'ENVIO_REPETIDO_DISTINTO' }));

    await expect(enviar('a', llamada)).rejects.toThrow();
    await expect(enviar('a', llamada)).rejects.toThrow();

    expect(llamada.mock.calls[1][0]).not.toBe(llamada.mock.calls[0][0]);
  });

  it('funciona sin crypto.randomUUID, como en un teléfono que entra por http', async () => {
    vi.stubGlobal('crypto', {});
    const llamada = vi.fn().mockResolvedValue('ok');

    await crearEnvios()('a', llamada);

    expect(llamada.mock.calls[0][0]).toMatch(/^[A-Za-z0-9_-]{8,80}$/);
    vi.unstubAllGlobals();
  });
});
