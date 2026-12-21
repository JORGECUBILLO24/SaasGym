/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** URL base de la API, por ejemplo https://saasgym-api.onrender.com/api. */
  readonly VITE_API_BASE_URL?: string;
  /** Raíz de la API para despertarla desde Login y Registro, por ejemplo https://spartangym-api.onrender.com (sin /api). */
  readonly VITE_API_DIRECTA_URL?: string;
}
