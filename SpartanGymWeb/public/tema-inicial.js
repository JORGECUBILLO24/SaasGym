// Aplica el tema y los colores guardados antes del primer pintado (evita el parpadeo).
// Está en un archivo aparte y no en línea para que la Content-Security-Policy no permita scripts en línea.
(() => {
  const clave = 'saasGym.settings';
  const temasValidos = ['light', 'dark', 'system'];
  const obtenerTemaSistema = () =>
    window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches
      ? 'light'
      : 'dark';

  let preferencia;

  try {
    const configuracion = JSON.parse(window.localStorage.getItem(clave) || '{}');
    const nombreGimnasio = typeof configuracion.gymName === 'string' && configuracion.gymName.trim()
      ? configuracion.gymName.trim()
      : '';
    // La portada del producto, sus páginas legales, la plataforma y las de /g/… no son del gimnasio guardado: ahí
    // quedan el título y el icono de index.html.
    const sinMarcaGuardada = /^\/(privacidad|terminos|cookies|plataforma(\/.*)?|g\/.*)?\/?$/.test(window.location.pathname);
    if (nombreGimnasio && !sinMarcaGuardada) document.title = nombreGimnasio;
    const favicon = document.querySelector('link[rel="icon"]');
    const iniciales = nombreGimnasio
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map((palabra) => palabra[0])
      .join('')
      .replace(/[^a-z0-9]/gi, '')
      .toUpperCase() || 'GY';
    if (favicon && nombreGimnasio && !sinMarcaGuardada) {
      const colorDelGimnasio = /^#[0-9a-f]{6}$/i.test(configuracion.accentColor || '') ? configuracion.accentColor : '#1f5cb8';
      const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="18" fill="#090909"/><path d="M8 32h8m32 0h8M16 25v14m32-14v14M21 32h22" stroke="${colorDelGimnasio}" stroke-width="5" stroke-linecap="round"/><text x="32" y="57" text-anchor="middle" font-family="system-ui,sans-serif" font-size="12" font-weight="800" fill="#fff">${iniciales}</text></svg>`;
      favicon.href = `data:image/svg+xml,${encodeURIComponent(svg)}`;
    }
    const temaGuardado = temasValidos.includes(configuracion.theme) ? configuracion.theme : 'system';
    preferencia = temaGuardado === 'system' || configuracion.themeSource === 'user'
      ? temaGuardado
      : 'system';
    const colorValido = (valor, respaldo) => /^#[0-9a-f]{6}$/i.test(valor || '') ? valor : respaldo;
    const principal = colorValido(configuracion.accentColor, '#1f5cb8');
    const hover = colorValido(configuracion.accentHoverColor, '#174a97');
    const suave = colorValido(configuracion.accentSoftColor, '#0b2347');
    const rgb = [
      Number.parseInt(principal.slice(1, 3), 16),
      Number.parseInt(principal.slice(3, 5), 16),
      Number.parseInt(principal.slice(5, 7), 16),
    ].join(', ');

    document.documentElement.style.setProperty('--accent-color', principal);
    document.documentElement.style.setProperty('--accent-hover-color', hover);
    document.documentElement.style.setProperty('--accent-soft-color', suave);
    document.documentElement.style.setProperty('--accent-rgb', rgb);
    // Blanco si se lee sobre el color (4.5:1); si no, negro. La misma cuenta que textoSobre() en la app.
    const textoSobre = (hex) => {
      const [r, g, b] = [1, 3, 5]
        .map((i) => Number.parseInt(hex.slice(i, i + 2), 16) / 255)
        .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
      return 1.05 / (0.2126 * r + 0.7152 * g + 0.0722 * b + 0.05) >= 4.5 ? '#ffffff' : '#000000';
    };
    document.documentElement.style.setProperty('--accent-sobre', textoSobre(principal));
    document.documentElement.style.setProperty('--accent-sobre-hover', textoSobre(hover));
  } catch {
    preferencia = 'system';
  }

  document.documentElement.dataset.theme =
    preferencia === 'system' ? obtenerTemaSistema() : preferencia;
  document.documentElement.dataset.themePreference = preferencia;
})();
