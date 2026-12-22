import VentaProductosCompartida from '../../../components/VentaProductosCompartida';

const VentaProductos = () => (
  <VentaProductosCompartida
    subtitulo="Recepción"
    titulo="Venta de productos"
    descripcion="Vende suplementos, bebidas o accesorios desde recepción y genera factura con cliente eventual o socio registrado."
    mostrarPedidos={false}
  />
);

export default VentaProductos;
