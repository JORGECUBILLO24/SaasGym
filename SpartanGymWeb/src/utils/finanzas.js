export const SIN_CATEGORIA = 'Sin categoría';

const clave = (texto) => texto.toLocaleLowerCase('es');

export const tipoDeMovimiento = (movimiento) => String(movimiento?.tipo ?? '').trim().toLowerCase();

// Se suma en centavos enteros: con decimales, 0.10 + 0.20 - 0.30 no da cero.
const enCentavos = (monto) => {
  const numero = Number(monto);
  return Number.isFinite(numero) ? Math.round(numero * 100) : 0;
};

const conSigno = (movimiento) => {
  const tipo = tipoDeMovimiento(movimiento);
  if (tipo === 'ingreso') return enCentavos(movimiento.monto);
  return tipo === 'gasto' ? -enCentavos(movimiento.monto) : 0;
};

/**
 * Balance neto y balance por categoría salen de la misma cuenta, así que las categorías siempre
 * suman el balance. Aparecen las de `categoriasBase` (aunque estén en cero) y todas las que
 * traigan los movimientos; las vacías van juntas en «Sin categoría».
 */
export const resumirFinanzas = (movimientos, categoriasBase = []) => {
  const grupos = new Map(categoriasBase.map((categoria) => [clave(categoria), { categoria, centavos: 0, movimientos: 0 }]));
  let ingresos = 0;
  let egresos = 0;
  let ingresosCount = 0;

  movimientos.forEach((movimiento) => {
    const valor = conSigno(movimiento);
    if (tipoDeMovimiento(movimiento) === 'ingreso') {
      ingresos += valor;
      ingresosCount += 1;
    } else {
      egresos -= valor;
    }
    const categoria = String(movimiento.categoria ?? '').trim() || SIN_CATEGORIA;
    const grupo = grupos.get(clave(categoria)) ?? { categoria, centavos: 0, movimientos: 0 };
    grupo.centavos += valor;
    grupo.movimientos += 1;
    grupos.set(clave(categoria), grupo);
  });

  // Primero las de siempre, luego las demás por nombre y «Sin categoría» al final.
  const posicion = (grupo) => {
    const indice = categoriasBase.indexOf(grupo.categoria);
    if (indice >= 0) return indice;
    return categoriasBase.length + (grupo.categoria === SIN_CATEGORIA ? 1 : 0);
  };
  const porCategoria = [...grupos.values()]
    .sort((a, b) => posicion(a) - posicion(b) || a.categoria.localeCompare(b.categoria, 'es'))
    .map((grupo) => ({ categoria: grupo.categoria, balance: grupo.centavos / 100, movimientos: grupo.movimientos }));

  return {
    ingresos: ingresos / 100,
    egresos: egresos / 100,
    balance: (ingresos - egresos) / 100,
    ingresosCount,
    porCategoria,
  };
};
