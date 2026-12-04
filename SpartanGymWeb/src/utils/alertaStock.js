// Existencia que se puede vender: en un preparado la calcula la API según sus insumos.
export const existenciaDe = (producto) => Number(producto?.disponible ?? producto?.stock ?? 0);

// Un insumo en gramos o mililitros no está "bajo" con 5: se avisa cuando queda poco en su unidad.
export const umbralDe = (producto) => (producto?.unidad === 'g' || producto?.unidad === 'ml' ? 500 : 5);

export const enAlerta = (producto) => existenciaDe(producto) <= umbralDe(producto);

/** Productos en alerta, primero los que tienen menos existencia respecto de su umbral. */
export const productosEnAlerta = (productos = []) => productos
  .filter(enAlerta)
  .sort((a, b) => existenciaDe(a) / umbralDe(a) - existenciaDe(b) / umbralDe(b));
