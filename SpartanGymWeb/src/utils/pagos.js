const sumar = (pagos) => pagos.reduce((total, pago) => total + Number(pago.monto || 0), 0);

// La API compara el estado sin distinguir mayúsculas.
const conEstado = (pagos, estado) => pagos.filter((pago) => String(pago.estado || '').toLowerCase() === estado);

/** Lo cobrado de verdad y lo que falta confirmar, cada uno con su cantidad: nunca se suman juntos. */
export const resumirPagos = (pagos) => {
  const confirmados = conEstado(pagos, 'confirmado');
  const pendientes = conEstado(pagos, 'pendiente');

  return {
    recaudado: sumar(confirmados),
    confirmados: confirmados.length,
    porConfirmar: sumar(pendientes),
    pendientes: pendientes.length,
  };
};
