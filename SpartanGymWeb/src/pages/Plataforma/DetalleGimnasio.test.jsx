import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { hoyLocal } from '../../utils/fechaLocal';
import DetalleGimnasio from './DetalleGimnasio';

const mocks = vi.hoisted(() => Object.fromEntries([
  'detalle', 'administradores', 'enlaceAcceso', 'cambiarEstado', 'cambiarMoneda',
  'cambiarPrecio', 'cambiarVigencia', 'darDias', 'registrarPago', 'anularPago', 'planes', 'cambiarPlan',
  'reembolsar', 'anularReembolso', 'promociones', 'ponerDescuento', 'quitarDescuento',
].map((nombre) => [nombre, vi.fn()])));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const SUSCRIPCION = {
  estado: 'POR_VENCER', enPrueba: false, proximoCobro: '2027-03-15', diasRestantes: 5, total: 13.5, monedaCobro: 'USD', porDarDeBaja: false,
  modalidad: 'COBRO', precioBase: 10, extras: [{ nombre: 'Sucursal extra', monto: 3.5 }], seSuspendeEl: '2027-03-19', suspendidoDesde: null, subtotal: 13.5, descuento: null,
};
const PAGO = {
  id: 'p1', fecha: '2027-02-14', monto: 13.5, moneda: 'USD', metodo: 'Transferencia', meses: 1, nota: 'Recibo 12', registradoPor: 'plataforma@ejemplo.test',
  registradoEn: '2027-02-14T16:00:00Z', anulado: false, anuladoPor: null, anuladoEn: null, anuladoMotivo: null, reembolsos: [],
};
const TODO = ['TIENDA', 'FINANZAS', 'REPORTES', 'RUTINAS', 'PAGINA', 'COMIDAS_IA'];
const PLANES = [
  { id: 'uno', nombre: 'Uno', precio: 10, moneda: 'USD', maxSucursales: 1, maxPersonal: 4, maxSocios: null, modulos: ['TIENDA'], activo: true, gimnasios: 1 },
  { id: 'dos', nombre: 'Dos', precio: 25, moneda: 'USD', maxSucursales: 5, maxPersonal: 20, maxSocios: 500, modulos: TODO, activo: true, gimnasios: 0 },
  { id: 'viejo', nombre: 'Viejo', precio: 5, moneda: 'USD', maxSucursales: 1, maxPersonal: 1, maxSocios: 1, modulos: [], activo: false, gimnasios: 0 },
];
const EN_UNO = {
  id: 'uno', nombre: 'Uno', sucursales: { usados: 3, maximo: 1, adicionales: 0 }, personal: { usados: 4, maximo: 4, adicionales: 0 },
  socios: { usados: 97, maximo: null, adicionales: 0 }, modulos: ['TIENDA'], modulosAdicionales: [],
};
const GIMNASIO = {
  id: 'g1', nombre: 'Iron Norte', slug: 'iron-norte', moneda: 'NIO', activo: true, fechaAlta: '2026-07-10T15:00:00Z', sucursales: 3,
  sociosRegistrados: 128, sociosConAccesoHoy: 97, ultimaActividad: '2026-12-21T02:15:00Z', correo: 'hola@iron.test', telefono: '2222-0000',
  sociosNuevosPorMes: Array.from({ length: 12 }, (_, i) => ({ mes: `2026-${String(i + 1).padStart(2, '0')}`, cantidad: i })),
  suscripcion: SUSCRIPCION, plan: EN_UNO, pagos: [PAGO],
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

  it('muestra cuánto usa del plan y si se pasó', async () => {
    await abrir();
    const plan = within(screen.getByRole('region', { name: 'Plan Uno' }));
    expect(plan.getByText('3 de 1')).toBeInTheDocument();
    expect(plan.getByText(/Pasa del límite/)).toBeInTheDocument();
    expect(plan.getByText('4 de 4')).toBeInTheDocument();
    expect(plan.getByText('97, sin límite')).toBeInTheDocument();
  });

  it('se le da más sin cambiarle el plan ni el precio', async () => {
    mocks.planes.mockResolvedValue(PLANES);
    mocks.cambiarPlan.mockResolvedValue({});
    await abrir();
    pulsar('Cambiar plan o dar más');
    await dialogo().findByLabelText('Plan');
    expect(dialogo().getByRole('status')).toHaveTextContent('Ya usa más de lo que permite en: sucursales.');
    escribir('Sucursales', '2');
    expect(dialogo().queryByRole('status')).not.toBeInTheDocument();
    fireEvent.click(dialogo().getByRole('checkbox', { name: /^Finanzas/ }));
    pulsar('Guardar plan', dialogo());
    await waitFor(() => expect(mocks.cambiarPlan).toHaveBeenCalledExactlyOnceWith('g1', {
      planId: 'uno', sucursalesAdicionales: 2, personalAdicional: 0, sociosAdicionales: 0, modulosAdicionales: ['FINANZAS'], usarPrecioDelPlan: false,
    }));
    expect(await screen.findByText('Plan guardado.')).toHaveFocus();
  });

  it('al cambiar de plan propone su precio, y el plan retirado no se ofrece', async () => {
    mocks.planes.mockResolvedValue(PLANES);
    mocks.cambiarPlan.mockResolvedValue({});
    await abrir();
    pulsar('Cambiar plan o dar más');
    const selector = await dialogo().findByLabelText('Plan');
    expect(within(selector).getAllByRole('option').map(({ value }) => value)).toEqual(['', 'uno', 'dos']);
    escribir('Plan', 'dos');
    expect(dialogo().getByRole('checkbox', { name: /Cobrarle US\$ 25.00 al mes/ })).toBeChecked();
    pulsar('Guardar plan', dialogo());
    await waitFor(() => expect(mocks.cambiarPlan).toHaveBeenCalledWith('g1', expect.objectContaining({ planId: 'dos', usarPrecioDelPlan: true })));
  });

  const DESCUENTO = { promocionId: 'x', nombre: 'Apertura', tipo: 'PORCENTAJE', valor: 20, monto: 2.7, hasta: '2027-05-15' };
  const promocion = (id, cambios = {}) => ({
    id, nombre: id, tipo: 'PORCENTAJE', valor: 50, moneda: null, meses: 2, planId: null, empiezaEl: null, terminaEl: null, publica: true, activa: true, ...cambios,
  });

  it('el descuento se ve en el precio, y se puede quitar', async () => {
    mocks.quitarDescuento.mockResolvedValue({});
    await abrir(conSuscripcion({ total: 10.8, descuento: DESCUENTO }));
    const suscripcion = screen.getByRole('region', { name: 'Suscripción' });
    ['US$ 10.80', 'Apertura, 20 % (hasta el 15 may 2027)', '- US$ 2.70'].forEach((texto) => expect(suscripcion).toHaveTextContent(texto));
    pulsar('Quitar descuento');
    expect(screen.getByRole('dialog')).toHaveTextContent('vuelve a pagar US$ 13.50 al mes');
    pulsar('Sí, quitar', dialogo());
    await waitFor(() => expect(mocks.quitarDescuento).toHaveBeenCalledWith('g1'));
  });

  it('solo ofrece las promociones que hoy le sirven', async () => {
    mocks.promociones.mockResolvedValue([
      promocion('Buena'), promocion('De otro plan', { planId: 'dos' }), promocion('Retirada', { activa: false }),
      promocion('En córdobas', { tipo: 'MONTO', moneda: 'NIO' }), promocion('Terminada', { terminaEl: '2020-01-01' }),
    ]);
    mocks.ponerDescuento.mockResolvedValue({});
    await abrir();
    pulsar('Dar descuento');
    const opciones = within(await dialogo().findByLabelText('Promoción')).getAllByRole('option').map((opcion) => opcion.textContent);
    expect(opciones).toEqual(['Buena: 50 % menos los primeros 2 meses', 'Un descuento solo para este cliente']);
    expect(screen.getByRole('dialog')).toHaveTextContent('Pagará US$ 6.75 al mes en vez de US$ 13.50. 2 meses desde el 15 mar 2027');
    pulsar('Guardar descuento', dialogo());
    await waitFor(() => expect(mocks.ponerDescuento).toHaveBeenCalledWith('g1', { promocionId: 'Buena' }));
  });

  it('a un cliente se le da un descuento solo suyo', async () => {
    mocks.promociones.mockResolvedValue([]);
    mocks.ponerDescuento.mockResolvedValue({});
    await abrir();
    pulsar('Dar descuento');
    await dialogo().findByText(/Ninguna promoción de hoy/);
    escribir('Nombre del descuento', ' Fundador ');
    fireEvent.change(dialogo().getByLabelText('Descuenta'), { target: { value: 'MONTO' } });
    escribir('Monto al mes', '3.5');
    pulsar('Guardar descuento', dialogo());
    await waitFor(() => expect(mocks.ponerDescuento).toHaveBeenCalledWith('g1', { nombre: 'Fundador', tipo: 'MONTO', valor: 3.5, meses: null }));
  });

  it('al pagar varios meses, los que empiezan sin descuento van a precio completo', async () => {
    await abrir(conSuscripcion({ total: 10.8, descuento: DESCUENTO }));
    pulsar('Registrar pago');
    escribir('Meses que cubre', '3');
    // 15 mar y 15 abr con descuento; el 15 may ya no.
    expect(dialogo().getByLabelText('Monto en dólares')).toHaveValue(35.1);
  });

  it('reembolsa una parte con una sola clave, y pregunta si eso lo suspende', async () => {
    mocks.reembolsar.mockRejectedValueOnce(problema('CONFIRMAR_SUSPENSION', 'Quedaría suspendido.')).mockResolvedValue({});
    await abrir({ ...GIMNASIO, pagos: [{ ...PAGO, fecha: '2026-02-14' }] });
    pulsar('Reembolsar el pago del 14 feb 2026');
    expect(dialogo().getByLabelText('Meses que se le quitan')).toHaveValue(1);
    escribir('Cuánto se devuelve, en dólares', '5');
    escribir('Motivo', ' Se fue ');
    pulsar('Registrar reembolso', dialogo());
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Quedaría suspendido.');
    pulsar('Sí, suspender ahora', dialogo());
    await waitFor(() => expect(mocks.reembolsar).toHaveBeenCalledTimes(2));
    const [primero, segundo] = mocks.reembolsar.mock.calls;
    expect(primero).toEqual(['g1', 'p1', { clave: expect.any(String), fecha: hoyLocal(), monto: 5, metodo: 'Transferencia', motivo: 'Se fue', meses: 1 }]);
    expect(segundo[2]).toEqual({ ...primero[2], confirmarSuspension: true });
  });

  it('un pago con reembolso no se anula; el reembolso sí', async () => {
    const reembolso = { id: 'r1', fecha: '2027-02-20', monto: 13.5, metodo: 'Efectivo', motivo: 'Se fue', meses: 1, registradoPor: 'plataforma@ejemplo.test', anulado: false };
    mocks.anularReembolso.mockResolvedValue({});
    await abrir({ ...GIMNASIO, pagos: [{ ...PAGO, reembolsos: [reembolso] }] });
    expect(screen.getByRole('list', { name: 'Reembolsos del pago del 14 feb 2027' })).toHaveTextContent('Se devolvieron US$ 13.50 el 20 feb 2027');
    expect(screen.queryByRole('button', { name: /^(Anular|Reembolsar) el pago/ })).not.toBeInTheDocument();
    pulsar('Anular el reembolso del 20 feb 2027');
    escribir('Motivo', 'Se anotó mal');
    pulsar('Anular reembolso', dialogo());
    await waitFor(() => expect(mocks.anularReembolso).toHaveBeenCalledWith('g1', 'p1', 'r1', { motivo: 'Se anotó mal' }));
  });

  it('se le puede quitar el plan', async () => {
    mocks.planes.mockResolvedValue(PLANES);
    mocks.cambiarPlan.mockResolvedValue({});
    await abrir();
    pulsar('Cambiar plan o dar más');
    await dialogo().findByLabelText('Plan');
    escribir('Plan', '');
    pulsar('Guardar plan', dialogo());
    await waitFor(() => expect(mocks.cambiarPlan).toHaveBeenCalledWith('g1', { planId: null }));
  });

  it('un gimnasio en prueba lo dice, en vez de cobrar cero al mes', async () => {
    await abrir(conSuscripcion({ estado: 'PRUEBA', enPrueba: true, modalidad: 'PRUEBA', total: 0, precioBase: 0, extras: [] }));
    const suscripcion = screen.getByRole('region', { name: 'Suscripción' });
    expect(suscripcion).toHaveTextContent('Está en prueba: todavía no paga mensualidad.');
    expect(suscripcion).not.toHaveTextContent(/al mes|0\.00/);
  });

  it('lleva a la página pública del gimnasio, salvo que esté suspendido', async () => {
    await abrir();
    expect(screen.getByRole('link', { name: 'Ver su página' })).toHaveAttribute('href', '/g/iron-norte');
    cleanup();
    await abrir({ ...GIMNASIO, activo: false });
    expect(screen.queryByRole('link', { name: 'Ver su página' })).not.toBeInTheDocument();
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
    expect(await dialogo().findByRole('alert')).toHaveTextContent('No sabemos si se guardó');
    expect(mocks.registrarPago).toHaveBeenCalledOnce();

    pulsar('Registrar', dialogo());
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const [primera, segunda] = mocks.registrarPago.mock.calls;
    expect(primera).toEqual(['g1', { clave: expect.stringMatching(/^[0-9a-f-]{36}$/), fecha: hoyLocal(), monto: 27, metodo: 'Efectivo', meses: 2, nota: undefined }]);
    expect(segunda).toEqual(primera);
    expect(screen.getByRole('status')).toHaveTextContent('Pago registrado');
    expect(mocks.detalle).toHaveBeenCalledTimes(2);
  });

  it('si no se supo si se guardó, al cerrar se vuelve a pedir antes de dejar registrar otro', async () => {
    mocks.registrarPago.mockRejectedValue(new TypeError('Failed to fetch'));
    await abrir();
    pulsar('Registrar pago');
    pulsar('Registrar', dialogo());
    await dialogo().findByRole('alert');
    let responder;
    mocks.detalle.mockReturnValue(new Promise((resolver) => { responder = resolver; }));
    pulsar('Cancelar', dialogo());
    expect(mocks.detalle).toHaveBeenCalledTimes(2);
    expect(screen.getByRole('button', { name: 'Registrar pago' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Dar días' })).toBeDisabled();
    responder({ ...GIMNASIO, pagos: [{ ...PAGO, id: 'p2', fecha: '2027-03-01' }, PAGO] });
    expect(await screen.findByText(/1 mar 2027/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Registrar pago' })).toBeEnabled();
  });

  it('cancelar sin haber enviado no vuelve a pedir nada', async () => {
    await abrir();
    pulsar('Registrar pago');
    pulsar('Cancelar', dialogo());
    expect(mocks.detalle).toHaveBeenCalledOnce();
  });

  it('mientras se envía no se puede cambiar ni cerrar nada', async () => {
    let fallar;
    mocks.registrarPago.mockReturnValue(new Promise((_, rechazar) => { fallar = rechazar; }));
    await abrir();
    pulsar('Registrar pago');
    pulsar('Registrar', dialogo());
    expect(dialogo().getByLabelText('Monto en dólares')).toBeDisabled();
    expect(dialogo().getByRole('button', { name: 'Registrando…' })).toHaveFocus();
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    fallar(problema('REGLA_NEGOCIO', 'Fecha no válida.'));
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Fecha no válida.');
    expect(dialogo().getByLabelText('Monto en dólares')).toBeEnabled();
  });

  it('precio por meses sale en centavos exactos', async () => {
    await abrir(conSuscripcion({ total: 13.1 }));
    pulsar('Registrar pago');
    escribir('Meses que cubre', '3');
    expect(dialogo().getByLabelText('Monto en dólares')).toHaveValue(39.3);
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

  it('anular uno que deja suspendido al gimnasio se confirma', async () => {
    mocks.anularPago.mockRejectedValueOnce(problema('CONFIRMAR_SUSPENSION', 'Queda suspendido.')).mockResolvedValue({ pago: PAGO, suscripcion: SUSCRIPCION });
    await abrir();
    pulsar('Anular el pago del 14 feb 2027');
    escribir('Motivo', 'Repetido');
    pulsar('Anular pago', dialogo());
    fireEvent.click(await dialogo().findByRole('button', { name: 'Sí, suspender ahora' }));
    await waitFor(() => expect(mocks.anularPago).toHaveBeenLastCalledWith('g1', 'p1', { motivo: 'Repetido', confirmarSuspension: true }));
    // El botón «Anular» de ese pago se va: el foco pasa al aviso y no se pierde.
    await waitFor(() => expect(screen.getByRole('status')).toHaveFocus());
  });

  it('cada pago se ve en la moneda en que se cobró', async () => {
    await abrir({ ...GIMNASIO, pagos: [PAGO, { ...PAGO, id: 'p0', monto: 500, moneda: 'NIO' }] });
    const pagos = screen.getByRole('region', { name: 'Pagos' });
    expect(pagos).toHaveTextContent('US$ 13.50');
    expect(pagos).toHaveTextContent('C$ 500.00');
  });

  it('suspendido por pago, la línea dice desde cuándo de verdad', async () => {
    await abrir(conSuscripcion({ estado: 'SUSPENDIDO_POR_PAGO', diasRestantes: -40, proximoCobro: '2027-01-15', seSuspendeEl: '2027-01-19', suspendidoDesde: '2027-02-20' }));
    const fechas = within(screen.getByRole('list', { name: 'Fechas de la suscripción' })).getAllByRole('listitem');
    expect(fechas.map((fecha) => fecha.textContent)).toEqual([
      '15 ene 2027Venció hace 40 días', '20 feb 2027Se suspendió', expect.stringMatching(/Hoy$/),
    ]);
  });

  it('guardar la moneda no cierra un enlace que todavía no se copió', async () => {
    let guardar;
    mocks.cambiarMoneda.mockReturnValue(new Promise((resolver) => { guardar = resolver; }));
    mocks.enlaceAcceso.mockResolvedValue({ enlace: 'https://web.ejemplo.test/r?token=abc', vence: '2026-12-22T02:30:00Z' });
    await abrir();
    fireEvent.change(screen.getByLabelText('Moneda del gimnasio'), { target: { value: 'USD' } });
    pulsar('Guardar moneda');
    pulsar('Restaurar acceso');
    fireEvent.click(await dialogo().findByRole('radio', { name: /Ana Pérez/ }));
    pulsar('Generar enlace', dialogo());
    await screen.findByLabelText('Enlace de acceso');
    guardar({ id: 'g1', moneda: 'USD' });
    await waitFor(() => expect(mocks.detalle).toHaveBeenCalledTimes(2));
    expect(screen.getByLabelText('Enlace de acceso')).toBeInTheDocument();
  });

  it('una respuesta que llega tarde no pisa a la última', async () => {
    const respuestas = [];
    mocks.registrarPago.mockResolvedValue({ pago: PAGO, suscripcion: SUSCRIPCION });
    mocks.cambiarEstado.mockResolvedValue({ id: 'g1', activo: false });
    await abrir();
    mocks.detalle.mockImplementation(() => new Promise((resolver) => { respuestas.push(resolver); }));
    pulsar('Registrar pago');
    pulsar('Registrar', dialogo());
    await waitFor(() => expect(respuestas).toHaveLength(1));
    pulsar('Suspender gimnasio');
    pulsar('Sí, suspender', dialogo());
    await waitFor(() => expect(respuestas).toHaveLength(2));
    respuestas[1]({ ...GIMNASIO, activo: false });
    await screen.findByRole('button', { name: 'Reactivar gimnasio' });
    await act(async () => respuestas[0](GIMNASIO));
    expect(screen.getByRole('button', { name: 'Reactivar gimnasio' })).toBeInTheDocument();
  });

  it('un solo socio va en singular', async () => {
    await abrir({ ...GIMNASIO, sociosConAccesoHoy: 1 });
    pulsar('Suspender gimnasio');
    expect(screen.getByRole('dialog')).toHaveTextContent('1 socio con acceso');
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
    expect(await screen.findByLabelText('Enlace de acceso')).toHaveValue('https://web.ejemplo.test/r?token=abc');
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
    mocks.administradores.mockRejectedValueOnce(new Error('Error 503'));
    render(
      <MemoryRouter initialEntries={['/plataforma/gimnasios/g1']}>
        <Routes><Route path="/plataforma/gimnasios/:id" element={<DetalleGimnasio />} /></Routes>
      </MemoryRouter>,
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Gimnasio no encontrado.');
    pulsar('Reintentar');
    expect(await screen.findByRole('heading', { level: 1, name: 'Iron Norte' })).toBeInTheDocument();
    expect(await screen.findByText('Ana Pérez')).toBeInTheDocument();
  });
});
