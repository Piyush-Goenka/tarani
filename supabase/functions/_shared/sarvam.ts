import type { Lang } from "./contracts/types.ts";
import { ProviderError } from "./http.ts";

export function sarvamLanguage(lang: Lang): string {
  return lang === "or" ? "od-IN" : `${lang}-IN`;
}

export async function sarvamPost(
  fetchFn: typeof fetch,
  apiKey: string,
  endpoint: "speech-to-text" | "text-to-speech",
  body: FormData | Record<string, unknown>,
): Promise<Record<string, unknown>> {
  const headers = new Headers({
    "api-subscription-key": apiKey,
    accept: "application/json",
  });
  const multipart = body instanceof FormData;
  if (!multipart) headers.set("content-type", "application/json");

  let response: Response;
  try {
    response = await fetchFn(`https://api.sarvam.ai/${endpoint}`, {
      method: "POST",
      headers,
      body: multipart ? body : JSON.stringify(body),
    });
  } catch {
    throw new ProviderError("sarvam", 0, `${endpoint}: no response`);
  }
  if (!response.ok) {
    await response.body?.cancel().catch(() => {});
    throw new ProviderError(
      "sarvam",
      response.status,
      `${endpoint} answered ${response.status}`,
    );
  }

  const reply: unknown = await response.json().catch(() => null);
  if (typeof reply !== "object" || reply === null || Array.isArray(reply)) {
    throw new ProviderError(
      "sarvam",
      response.status,
      `${endpoint} answered without a JSON object`,
    );
  }
  return reply as Record<string, unknown>;
}
