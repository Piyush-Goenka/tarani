import { assertEquals, assertInstanceOf, assertRejects, assertThrows } from "@std/assert";
import { envFrom } from "../env.ts";
import { ProviderError } from "../http.ts";
import { sttFromEnv } from "../stt.ts";
import { SarvamStt } from "../stt_sarvam.ts";
import { ttsFromEnv } from "../tts.ts";
import { SarvamTts } from "../tts_sarvam.ts";

const WAV = "UklGRiQAAABXQVZFZm10IBAAAAABAAEAESsAACJWAAACABAAZGF0YQAAAAA=";
const wavBytes = Uint8Array.from(atob(WAV), (char) => char.charCodeAt(0));

Deno.test("Sarvam STT uploads WAV and enables code-mixed language detection", async () => {
  const fetchFn: typeof fetch = async (url, request) => {
    assertEquals(String(url), "https://api.sarvam.ai/speech-to-text");
    assertEquals(request?.method, "POST");
    assertEquals(
      new Headers(request?.headers).get("api-subscription-key"),
      "test-key",
    );
    const form = request?.body;
    assertInstanceOf(form, FormData);
    assertEquals(form.get("model"), "saaras:v4");
    assertEquals(form.get("language_code"), "unknown");
    assertEquals(form.get("mode"), "codemix");
    const file = form.get("file");
    assertInstanceOf(file, File);
    assertEquals(file.name, "audio.wav");
    assertEquals(file.type, "audio/wav");
    assertEquals(new Uint8Array(await file.arrayBuffer()), wavBytes);
    return Response.json({
      transcript: "  வணக்கம்  ",
      language_code: "ta-IN",
      language_probability: 0.93,
    });
  };
  const stt = new SarvamStt("test-key", fetchFn);
  assertEquals(await stt.transcribe(wavBytes, "audio/wav", null), {
    text: "வணக்கம்",
    raw_language: "ta-IN",
    confidence: 0.93,
  });
});

Deno.test("Sarvam STT maps a language hint and uses the fallback confidence", async () => {
  const fetchFn: typeof fetch = (_url, request) => {
    const form = request?.body;
    assertInstanceOf(form, FormData);
    assertEquals(form.get("language_code"), "od-IN");
    return Promise.resolve(
      Response.json({ transcript: "ନମସ୍କାର", language_code: "od-IN" }),
    );
  };
  const stt = new SarvamStt("test-key", fetchFn);
  assertEquals(await stt.transcribe(wavBytes, "audio/wav", "or"), {
    text: "ନମସ୍କାର",
    raw_language: "od-IN",
    confidence: 0.8,
  });
});

Deno.test("Sarvam STT preserves an empty transcript and absent language", async () => {
  const stt = new SarvamStt(
    "test-key",
    () => Promise.resolve(Response.json({ transcript: "", language_code: null })),
  );
  assertEquals(await stt.transcribe(wavBytes, "audio/wav", null), {
    text: "",
    raw_language: null,
    confidence: 0,
  });
});

Deno.test("Sarvam TTS sends the documented language code, maps Odia and English, and decodes WAV", async () => {
  const replies: unknown[] = [];
  const fetchFn: typeof fetch = (url, request) => {
    assertEquals(String(url), "https://api.sarvam.ai/text-to-speech");
    assertEquals(request?.method, "POST");
    const headers = new Headers(request?.headers);
    assertEquals(headers.get("api-subscription-key"), "test-key");
    assertEquals(headers.get("content-type"), "application/json");
    replies.push(JSON.parse(String(request?.body)));
    return Promise.resolve(Response.json({ audios: [WAV] }));
  };
  const tts = new SarvamTts("test-key", fetchFn);
  assertEquals(await tts.synthesize("ନମସ୍କାର", "or", 0.85), {
    audio: wavBytes,
    mime: "audio/wav",
  });
  assertEquals(await tts.synthesize("Hello", "en", 1), {
    audio: wavBytes,
    mime: "audio/wav",
  });
  const voice = {
    model: "bulbul:v4-flash",
    speaker: "shubh_enhi_ads",
    output_audio_codec: "wav",
  };
  assertEquals(replies, [
    { ...voice, text: "ନମସ୍କାର", language_code: "od-IN", pace: 0.85 },
    { ...voice, text: "Hello", language_code: "en-IN", pace: 1 },
  ]);
});

Deno.test("Speech settings select Sarvam independently and require its API key", () => {
  assertInstanceOf(
    sttFromEnv(envFrom({ STT_PROVIDER: "SARVAM", SARVAM_API_KEY: "test-key" })),
    SarvamStt,
  );
  assertInstanceOf(
    ttsFromEnv(envFrom({ TTS_PROVIDER: "sarvam", SARVAM_API_KEY: "test-key" })),
    SarvamTts,
  );
  assertThrows(
    () => sttFromEnv(envFrom({ STT_PROVIDER: "sarvam" })),
    Error,
    "SARVAM_API_KEY",
  );
  assertThrows(
    () => ttsFromEnv(envFrom({ TTS_PROVIDER: "sarvam" })),
    Error,
    "SARVAM_API_KEY",
  );
});

Deno.test("Sarvam preserves provider rate limits", async () => {
  const stt = new SarvamStt(
    "test-key",
    () => Promise.resolve(new Response("rate limited", { status: 429 })),
  );
  const error = await assertRejects(
    () => stt.transcribe(wavBytes, "audio/wav", null),
    ProviderError,
  );
  assertEquals([error.provider, error.status], ["sarvam", 429]);
});

Deno.test("Sarvam rejects malformed transcripts and audio", async () => {
  const stt = new SarvamStt(
    "test-key",
    () => Promise.resolve(Response.json({ transcript: 3 })),
  );
  await assertRejects(
    () => stt.transcribe(wavBytes, "audio/wav", null),
    ProviderError,
    "without a transcript",
  );

  const tts = new SarvamTts(
    "test-key",
    () => Promise.resolve(Response.json({ audios: [btoa("invalid clip")] })),
  );
  await assertRejects(
    () => tts.synthesize("Hello", "en", 1),
    ProviderError,
    "without a WAV header",
  );
});
