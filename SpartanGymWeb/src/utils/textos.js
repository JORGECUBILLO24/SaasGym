// La API guarda y compara algunos valores sin tilde. Se siguen enviando y comparando tal cual;
// solo cambia cómo se leen en pantalla.
const CON_TILDE = {
  'Sin membresia': 'Sin membresía',
  Definicion: 'Definición',
  Promocion: 'Promoción',
  Membresias: 'Membresías',
};

export const textoVisible = (valor) => CON_TILDE[valor] || valor || '';

/** «1 plan», «2 planes». */
export const plural = (n, uno, varios) => `${n} ${Number(n) === 1 ? uno : varios}`;

export const ETIQUETAS_ROL = {
  ROLE_ADMIN: 'Administrador',
  ROLE_RECEPCIONISTA: 'Recepcionista',
  ROLE_ENTRENADOR: 'Entrenador',
};

const VERDES = ['operativa', 'activo', 'activa', 'permitido', 'presente', 'completada', 'confirmado', 'pagado'];
const AMBAR = ['pendiente', 'pendiente de primer pago', 'próximamente', 'mantenimiento', 'vencida', 'vencido', 'sin membresia', 'suspendido', 'suspendida'];

/** Verde: operativa o hecho. Ámbar: falta algo (pago, renovación, apertura). Rojo: solo un rechazo o error. */
export const claseEstado = (estado) => {
  const valor = String(estado || '').toLowerCase();
  if (VERDES.includes(valor)) return 'border-ok/30 bg-ok/10 text-ok';
  if (AMBAR.includes(valor)) return 'border-aviso/30 bg-aviso/10 text-aviso';
  if (valor === 'denegado') return 'border-error/30 bg-error/10 text-error';
  return 'border-white/10 bg-white/5 text-gray-300';
};
