/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** <SUPABASE_URL>/functions/v1, set when building. Not needed for ?key=demo. */
  readonly VITE_BACKEND_BASE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
