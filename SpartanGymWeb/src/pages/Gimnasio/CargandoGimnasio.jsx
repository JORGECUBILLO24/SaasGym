const CargandoGimnasio = ({ children = 'Cargando…' }) => (
  <div role="status" aria-live="polite" className="flex min-h-dvh flex-col items-center justify-center gap-4 px-4 text-center text-gray-300">
    <span aria-hidden="true" className="loading-indicator" />
    <p className="text-sm font-medium">{children}</p>
  </div>
);

export default CargandoGimnasio;
