// Environment access for the Edge Functions: Supabase secrets in production, supabase/.env
// locally (see supabase/.env.example for every variable).

/** Reads one variable. The *FromEnv factories take one, so tests can pass envFrom({...}). */
export type Env = (name: string) => string | undefined;

/**
 * The real environment. Values are trimmed (a newline pasted after a key is dropped), and an
 * empty value counts as unset, so a blank line copied from .env.example means "use the default".
 */
export const env: Env = (name) => {
  const value = Deno.env.get(name)?.trim();
  return value ? value : undefined;
};

/** env, but throws when the variable is unset. For settings that have no default. */
export function requireEnv(name: string, from: Env = env): string {
  const value = from(name);
  if (value === undefined) throw new Error(`${name} is not set`);
  return value;
}

/** An Env over a plain object, for tests. Like env, it trims and treats "" as unset. */
export function envFrom(values: Record<string, string | undefined>): Env {
  return (name) => {
    const value = values[name]?.trim();
    return value ? value : undefined;
  };
}
