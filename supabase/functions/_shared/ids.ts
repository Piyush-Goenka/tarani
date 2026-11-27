// Hashes, tokens and pair codes. Tokens are stored only as sha256Hex hashes (devices.token_hash,
// members.member_token_hash); the raw token goes back to the phone once and is never stored.
import { PAIR_CODE_ALPHABET } from "./contracts/types.ts";

/** Lowercase hex SHA-256 of the UTF-8 bytes of s. */
export async function sha256Hex(s: string): Promise<string> {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));
  return Array.from(digest, (b) => b.toString(16).padStart(2, "0")).join("");
}

/** A random token: `bytes` random bytes (default 32) as unpadded base64url. */
export function newToken(bytes = 32): string {
  if (!Number.isInteger(bytes) || bytes < 1 || bytes > 1024) {
    throw new RangeError(`newToken: bytes must be an integer from 1 to 1024, got ${bytes}`);
  }
  let binary = "";
  for (const b of crypto.getRandomValues(new Uint8Array(bytes))) binary += String.fromCharCode(b);
  return btoa(binary).replaceAll("+", "-").replaceAll("/", "_").replace(/=+$/, "");
}

/**
 * Six characters from PAIR_CODE_ALPHABET (no I, L, O, 0 or 1), drawn without modulo bias:
 * random bytes at or above the largest multiple of the alphabet size are skipped.
 */
export function newPairCode(): string {
  const size = PAIR_CODE_ALPHABET.length;
  const limit = 256 - (256 % size);
  let code = "";
  while (code.length < 6) {
    for (const b of crypto.getRandomValues(new Uint8Array(16))) {
      if (b < limit && code.length < 6) code += PAIR_CODE_ALPHABET[b % size];
    }
  }
  return code;
}
