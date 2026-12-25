/** Punto de partida. Lo que va entre corchetes lo decide quien vende: con uno sin llenar no se publica. */
export const BORRADOR_REEMBOLSO = `Esta política explica cuándo te devolvemos el dinero de tu suscripción y cómo pedirlo.

# Cuándo puedes pedirlo
- En los primeros [número] días desde tu primer pago, si el sistema no es lo que necesitas.
- Si te cobramos dos veces o un monto equivocado, en cualquier momento.
- Si pagaste varios meses juntos y cancelas antes: [qué se devuelve de los meses que no usaste].

# Qué no se devuelve
- Los meses que ya usaste.
- [otros casos, o quita este punto]

# Cómo pedirlo
Escribe a [correo o WhatsApp] con el nombre de tu gimnasio, tu número de cliente, la fecha del pago y el motivo.

# Cuánto tarda
Respondemos en [número] días hábiles. Si procede, la devolución se hace por [medio] en [número] días hábiles.

# Qué pasa con tu servicio
Al devolverte un mes, ese mes deja de estar pagado. Tus datos se conservan [plazo] por si vuelves.

# Promociones
Si pagaste con descuento, se devuelve lo que pagaste, no el precio completo.`;

/** Lo que falta llenar: «[número]», «[medio]»… */
export const porLlenar = (texto) => [...new Set(texto.match(/\[[^\]\n]+\]/g) || [])];
