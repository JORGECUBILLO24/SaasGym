import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { hoyLocal } from '../../utils/fechaLocal';
import DetalleGimnasio from './DetalleGimnasio';

const mocks = vi.hoisted(() => Object.fromEntries([
  'detalle', 'administradores', 'enlaceAcceso', 'cambiarEstado', 'cambiarMoneda',
  'cambiarPrecio', 'cambiarVigencia', 'darDias', 'registrarPago', 'anularPago',
].map((nombre) => [nombre, vi.fn()])));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const SUSCRIPCION = {
  estado: 'POR_VENCER', enPrueba: false, proximoCobro: '2027-03-15', diasRestantes: 5, total: 13.5, monedaCobro: 'USD', porDarDeBaja: false,
  modalidad: 'COBRO', precioBase: 10, extras: [{ nombre: 'Sucursal extra', monto: 3.5 }], seSuspendeEl: '2027-03-19', suspendidoDesde: null,
};
const PAGO = {
  id: 'p1', fecha: '2027-02-14', monto: 13.5, moneda: 'USD', metodo: 'Transferencia', meses: 1, nota: 'Recibo 12', registradoPor: 'plataforma@ejemplo.test',
  registradoEn: '2027-02-14T16:00:00Z', anulado: false, anuladoPor: null, anuladoEn: null, anuladoMotivo: null,
};
const GIMNASIO = {
  id: 'g1', nombre: 'Iron Norte', slug: 'iron-norte', moneda: 'NIO', activo: true, fechaAlta: '2026-07-10T15:00:00Z', sucursales: 3,
  sociosRegistrados: 128, sociosConAccesoHoy: 97, ultimaActividad: '2026-12-21T02:15:00Z', correo: 'hola@iron.test', telefono: '2222-0000',
  sociosNuevosPorMes: Array.from({ length: 12 }, (_, i) => ({ mes: `2026-${String(i + 1).padStart(2, '0')}`, cantidad: i })),
  suscripcion: SUSCRIPCION, pagos: [PAGO],
  historial: [
    { tipo: 'PAGO_REGISTRADO', autor: 'plataforma@ejemplo.test', fecha: '2027-02-14T16:00:00Z', detalle: 'Un mes' },
    { tipo: 'SUSPENDIDO_POR_PAGO', autor: null, fecha: '2027-02-10T06:00:00Z', detalle: null },
  ],
};
const conSuscripcion = (cambios) => ({ ...GIMNASIO, suscripcion: { ...SUSCRIPCION, ...cambios } });
const problema = (codigo, mensaje) => Object.assign(new Error(mensaje), { codigo, status: 409 });

const abrir = async (gimnasio = GIMNASIO) => {
  mocks.detalle.mockResolvedValue(gimnasio);
  render(
    <MemoryRouter initialEntries={['/plataforma/gimnasios/g1']}>
      <Routes><Route path="/plataforma/gimnasios/:id" element={<DetalleGimnasio />} /></Routes>
    </MemoryRouter>,
  );
  await screen.findByRole('heading', { level: 1, name: gimnasio.nombre });
};
const pulsar = (nombre, dentro = screen) => fireEvent.click(dentro.getByRole('button', { name: nombre }));
const dialogo = () => within(screen.getByRole('dialog'));
const escribir = (etiqueta, valor) => fireEvent.change(dialogo().getByLabelText(etiqueta), { target: { value: valor } });

describe('detalle de un gimnasio', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mocks.administradores.mockResolvedValue([
      { id: 'u1', nombre: 'Ana Pérez', correo: 'ana@ejemplo.test' }, { id: 'u2', nombre: 'Luis Mora', correo: 'luis@ejemplo.test' },
    ]);
  });

  it('muestra contacto, administradores, suscripción, pagos e historial', async () => {
    await abrir();
    expect(screen.getByRole('link', { name: 'hola@iron.test' })).toHaveAttribute('href', 'mailto:hola@iron.test');
    expect(screen.getByRole('link', { name: '2222-0000' })).toHaveAttribute('href', 'tel:2222-0000');
    expect(await screen.findByText('Ana Pérez')).toBeInTheDocument();

    const suscripcion = screen.getByRole('region', { name: 'Suscripción' });
    ['Por vencer', 'US$ 13.50', 'Sucursal extra', 'US$ 3.50'].forEach((texto) => expect(suscripcion).toHaveTextContent(texto));
    // Son días, no instantes: en Managua no se corren al anterior.
    expect(suscripcion).toHaveTextContent('15 mar 2027');
    expect(suscripcion).toHaveTextContent('19 mar 2027');

    expect(screen.getByRole('region', { name: 'Pagos' })).toHaveTextContent('14 feb 2027');
    const historial = screen.getByRole('region', { name: 'Historial' });
    expect(historial).toHaveTextContent('Pago registrado');
    expect(historial).toHaveTextContent('Se suspendió por falta de pago');
    expect(historial).toHaveTextContent('Automático');
  });

  it('los socios nuevos por mes también se leen sin ver la gráfica', async () => {
    await abrir();
    const meses = within(screen.getByRole('list', { name: 'Socios nuevos por mes' })).getAllByRole('listitem');
    expect(meses).toHaveLength(12);
    expect(meses[11]).toHaveAccessibleName('dic 2026: 11 socios nuevos');
    expect(meses[1]).toHaveAccessibleName('feb 2026: 1 socio nuevo');
  });

  it('registrar un pago manda una sola clave aunque se reintente', async () => {
    mocks.registrarPago.mockRejectedValueOnce(new Error('Sin conexión')).mockResolvedValue({ pago: PAGO, suscripcion: SUSCRIPCION });
    await abrir();
    pulsar('Registrar pago');
    expect(dialogo().getByLabelText('Fecha del pago')).toHaveValue(hoyLocal());
    expect(dialogo().getByLabelText('Monto en dólares')).toHaveValue(13.5);
    escribir('Meses que cubre', '2');
    expect(dialogo().getByLabelText('Monto en dólares')).toHaveValue(27);
    escribir('Método', 'Efectivo');
    pulsar('Registrar', dialogo());
    pulsar(/Registra/, dialogo());
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Sin conexión');
    expect(mocks.registrarPago).toHaveBeenCalledOnce();

    pulsar('Registrar', dialogo());
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const [primera, segunda] = mocks.registrarPago.mock.calls;
    expect(primera).toEqual(['g1', { clave: expect.stringMatching(/^[0-9a-f-]{36}$/), fecha: hoyLocal(), monto: 27, metodo: 'Efectivo', meses: 2, nota: undefined }]);
    expect(segunda).toEqual(primera);
    expect(screen.getByRole('status')).toHaveTextContent('Pago registrado');
    expect(mocks.detalle).toHaveBeenCalledTimes(2);
  });

  it('un monto escrito a mano no cambia al tocar los meses', async () => {
    await abrir();
    pulsar('Registrar pago');
    escribir('Monto en dólares', '20');
    escribir('Meses que cubre', '3');
    expect(dialogo().getByLabelText('Monto en dólares')).toHaveValue(20);
  });

  it('cambiar el precio reemplaza todo y enseña el total antes de guardar', async () => {
    mocks.cambiarPrecio.mockResolvedValue(SUSCRIPCION);
    await abrir();
    pulsar('Cambiar precio');
    escribir('Precio base al mes', '20');
    pulsar('Agregar extra', dialogo());
    escribir('Nombre del extra 2', 'Soporte');
    escribir('Monto del extra 2', '4.25');
    pulsar('Quitar el extra 1', dialogo());
    expect(screen.getByRole('dialog')).toHaveTextContent('US$ 24.25');
    pulsar('Guardar precio', dialogo());
    await waitFor(() => expect(mocks.cambiarPrecio).toHaveBeenCalledExactlyOnceWith('g1', {
      precioBase: 20, monedaCobro: 'USD', extras: [{ nombre: 'Soporte', monto: 4.25 }],
    }));
  });

  it('dar días manda su clave', async () => {
    mocks.darDias.mockResolvedValue(SUSCRIPCION);
    await abrir();
    pulsar('Dar días');
    escribir('Días', '10');
    escribir('Nota (opcional)', 'Cortesía');
    pulsar('Dar días', dialogo());
    await waitFor(() => expect(mocks.darDias).toHaveBeenCalledExactlyOnceWith('g1', { clave: expect.any(String), dias: 10, nota: 'Cortesía' }));
  });

  it('una fecha que suspende en el acto pide confirmarlo; cambiar la fecha retira la pregunta', async () => {
    mocks.cambiarVigencia.mockRejectedValue(problema('CONFIRMAR_SUSPENSION', 'Con esa fecha el gimnasio queda suspendido.'));
    await abrir();
    pulsar('Cambiar cobro o fecha');
    escribir('Vence el', '2027-01-01');
    pulsar('Guardar', dialogo());
    expect(await dialogo().findByRole('alert')).toHaveTextContent('queda suspendido');
    expect(dialogo().getByRole('button', { name: 'Sí, suspender ahora' })).toBeInTheDocument();
    escribir('Vence el', '2027-01-02');
    expect(dialogo().queryByRole('button', { name: 'Sí, suspender ahora' })).not.toBeInTheDocument();

    pulsar('Guardar', dialogo());
    mocks.cambiarVigencia.mockResolvedValue(SUSCRIPCION);
    fireEvent.click(await dialogo().findByRole('button', { name: 'Sí, suspender ahora' }));
    await waitFor(() => expect(mocks.cambiarVigencia).toHaveBeenLastCalledWith('g1', { modalidad: 'COBRO', venceEl: '2027-01-02', confirmarSuspension: true }));
    expect(mocks.cambiarVigencia).toHaveBeenNthCalledWith(1, 'g1', { modalidad: 'COBRO', venceEl: '2027-01-01' });
  });

  it('sin cobro no manda fecha', async () => {
    mocks.cambiarVigencia.mockResolvedValue(SUSCRIPCION);
    await abrir();
    pulsar('Cambiar cobro o fecha');
    fireEvent.click(dialogo().getByRole('radio', { name: /Sin cobro/ }));
    expect(dialogo().queryByLabelText('Vence el')).not.toBeInTheDocument();
    pulsar('Guardar', dialogo());
    await waitFor(() => expect(mocks.cambiarVigencia).toHaveBeenCalledWith('g1', { modalidad: 'SIN_COBRO' }));
  });

  it('a un gimnasio sin cobro no se le dan días', async () => {
    await abrir(conSuscripcion({ estado: 'SIN_COBRO', modalidad: 'SIN_COBRO', proximoCobro: null, diasRestantes: null, seSuspendeEl: null, total: 0, precioBase: 0, extras: [] }));
    expect(screen.getByRole('region', { name: 'Suscripción' })).toHaveTextContent('No se le cobra');
    expect(screen.queryByRole('button', { name: 'Dar días' })).not.toBeInTheDocument();
  });

  it('anular un pago pide el motivo y lo deja a la vista', async () => {
    mocks.anularPago.mockResolvedValue({ pago: PAGO, suscripcion: SUSCRIPCION });
    await abrir({ ...GIMNASIO, pagos: [PAGO, { ...PAGO, id: 'p0', fecha: '2027-01-14', anulado: true, anuladoPor: 'plataforma@ejemplo.test', anuladoMotivo: 'Repetido' }] });
    const pagos = within(screen.getByRole('region', { name: 'Pagos' }));
    expect(screen.getByRole('region', { name: 'Pagos' })).toHaveTextContent('Anulado: Repetido');
    expect(pagos.getAllByRole('button', { name: /Anular/ })).toHaveLength(1);
    pulsar('Anular el pago del 14 feb 2027', pagos);
    escribir('Motivo', 'Se registró dos veces');
    pulsar('Anular pago', dialogo());
    await waitFor(() => expect(mocks.anularPago).toHaveBeenCalledExactlyOnceWith('g1', 'p1', { motivo: 'Se registró dos veces' }));
  });

  it('suspender explica a quién afecta; cancelar no llama a la API', async () => {
    mocks.cambiarEstado.mockResolvedValue({ id: 'g1', activo: false });
    await abrir();
    pulsar('Suspender gimnasio');
    const aviso = screen.getByRole('dialog', { name: '¿Suspender Iron Norte?' });
    ['administradores', 'recepción', 'entrenadores', '97 socios con acceso', 'No se borra nada'].forEach((texto) => expect(aviso).toHaveTextContent(texto));
    pulsar('Cancelar', dialogo());
    expect(mocks.cambiarEstado).not.toHaveBeenCalled();

    pulsar('Suspender gimnasio');
    pulsar('Sí, suspender', dialogo());
    await waitFor(() => expect(mocks.cambiarEstado).toHaveBeenCalledExactlyOnceWith('g1', false));
    expect(await screen.findByRole('status')).toHaveTextContent('Suspendido');
  });

  it('reactivar uno que además no ha pagado avisa que seguirá cerrado', async () => {
    mocks.cambiarEstado.mockResolvedValue({ id: 'g1', activo: true });
    await abrir({ ...conSuscripcion({ estado: 'SUSPENDIDO_POR_PAGO', diasRestantes: -9 }), activo: false });
    pulsar('Reactivar gimnasio');
    expect(screen.getByRole('dialog')).toHaveTextContent('seguirá suspendido por falta de pago');
    pulsar('Sí, reactivar', dialogo());
    await waitFor(() => expect(mocks.cambiarEstado).toHaveBeenCalledExactlyOnceWith('g1', true));
  });

  it('restaurar acceso: se elige a quién, se explica y sale el enlace', async () => {
    mocks.enlaceAcceso.mockResolvedValue({ enlace: 'https://web.ejemplo.test/r?token=abc', vence: '2026-12-22T02:30:00Z' });
    await abrir();
    pulsar('Restaurar acceso');
    expect(dialogo().getByRole('button', { name: 'Generar enlace' })).toBeDisabled();
    fireEvent.click(await dialogo().findByRole('radio', { name: /Luis Mora/ }));
    expect(screen.getByRole('dialog')).toHaveTextContent('Solo afecta a Luis Mora');
    pulsar('Generar enlace', dialogo());
    expect(await dialogo().findByLabelText('Enlace de acceso')).toHaveValue('https://web.ejemplo.test/r?token=abc');
    expect(mocks.enlaceAcceso).toHaveBeenCalledExactlyOnceWith('g1', 'u2');
    // Se muestra una sola vez: Escape no puede perderlo.
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(dialogo().getByLabelText('Enlace de acceso')).toBeInTheDocument();
    pulsar('Listo', dialogo());
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('un 409 al generar enseña el mensaje de la API', async () => {
    mocks.enlaceAcceso.mockRejectedValue(problema('CONFLICTO', 'Reactiva el gimnasio antes de restaurar el acceso.'));
    await abrir();
    pulsar('Restaurar acceso');
    fireEvent.click(await dialogo().findByRole('radio', { name: /Ana Pérez/ }));
    pulsar('Generar enlace', dialogo());
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Reactiva el gimnasio antes de restaurar el acceso.');
  });

  it('la moneda del gimnasio se cambia aparte y avisa que no convierte los montos', async () => {
    mocks.cambiarMoneda.mockResolvedValue({ id: 'g1', moneda: 'USD' });
    await abrir();
    expect(screen.getByRole('button', { name: 'Guardar moneda' })).toBeDisabled();
    expect(screen.getByText(/los montos guardados no se convierten/i)).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Moneda del gimnasio'), { target: { value: 'USD' } });
    pulsar('Guardar moneda');
    await waitFor(() => expect(mocks.cambiarMoneda).toHaveBeenCalledExactlyOnceWith('g1', 'USD'));
    expect(await screen.findByRole('status')).toHaveTextContent('Moneda actualizada');
  });

  it('si no carga, lo dice y deja reintentar', async () => {
    mocks.detalle.mockRejectedValueOnce(new Error('Gimnasio no encontrado.')).mockResolvedValue(GIMNASIO);
    render(
      <MemoryRouter initialEntries={['/plataforma/gimnasios/g1']}>
        <Routes><Route path="/plataforma/gimnasios/:id" element={<DetalleGimnasio />} /></Routes>
      </MemoryRouter>,
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Gimnasio no encontrado.');
    pulsar('Reintentar');
    expect(await screen.findByRole('heading', { level: 1, name: 'Iron Norte' })).toBeInTheDocument();
  });
});
