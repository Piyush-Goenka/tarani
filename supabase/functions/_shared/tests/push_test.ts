// Family push (CH-35): formatAlert, PushAlerter, FcmSender and alerterFromEnv. Nothing here touches
// the network: PushAlerter runs against a fake PushSender that records each push, and FcmSender
// against a mocked fetchFn and a throwaway RSA key made inside the test (never a real key).
import { assert, assertEquals, assertInstanceOf, assertStringIncludes } from "@std/assert";
import { jwtVerify } from "jose";
import { alerterFromEnv, NoopAlerter, type PushMessage, type PushSender } from "../alerter.ts";
import { ALERT_BODY_MAX_CHARS, dashboardUrl, formatAlert, PushAlerter } from "../alerter_push.ts";
import type { ActionRow } from "../contracts/types.ts";
import { envFrom } from "../env.ts";
import { FcmSender } from "../fcm.ts";
import type { Family } from "../repo.ts";
import { MemoryRepo } from "../repo_memory.ts";

const DASH = "https://dash.example.com";

const FAMILY: Family = {
  id: "8f3c2a10-5b7e-4d2a-9c1f-0a6b3e9d7c41",
  parent_name: "Asha",
  home_language: "hi",
  pair_code: "ABC234",
  view_key: "view-key-for-tests",
  spending_cap_inr: 1500,
};

/** A high-risk action row (a missed medicine); `over` replaces any field. */
function row(over: Partial<ActionRow> = {}): ActionRow {
  return {
    event_id: "5f0c2b1e-8a3d-4c6f-9b2e-000000000004",
    task_id: null,
    kind: "reminder_missed",
    risk: "high",
    summary_en: "Missed medicine: Sugar ki dawai",
    summary_parent: null,
    parent_language: "hi",
    payload: { reminder_id: "rem-2", label: "Sugar ki dawai", fired_at: "2026-11-28T09:00:00+05:30" },
    client_ts: "2026-11-28T09:20:00+05:30",
    seq: 4,
    server_ts: "2026-11-28T03:50:00.000Z",
    prev_hash: "0".repeat(64),
    hash: "1".repeat(64),
    ...over,
  };
}

/**
 * Asha's family in `repo`, with one member per entry of `tokens` (null: joined without Firebase).
 * Returns the stored family and the member ids in joining order.
 */
async function familyWith(tokens: (string | null)[], repo = new MemoryRepo()) {
  const n = repo.families.length + 1;
  const { id } = await repo.createFamily({
    parent_name: "Asha",
    home_language: "hi",
    pair_code: `ABC23${n + 3}`,
    view_key: `view-key-${n}`,
  });
  const memberIds: string[] = [];
  for (const fcm_token of tokens) {
    const member = await repo.createMember({
      family_id: id,
      display_name: `Member ${memberIds.length + 1}`,
      member_token_hash: `member-hash-${repo.members.length + 1}`,
      fcm_token,
    });
    memberIds.push(member.id);
  }
  const family = await repo.familyById(id);
  assert(family);
  return { repo, family, memberIds };
}

async function tokensOf(repo: MemoryRepo, familyId: string): Promise<(string | null)[]> {
  return (await repo.membersOf(familyId)).map((m) => m.fcm_token);
}

type SendResult = "ok" | "unregistered" | "error";

/**
 * A PushSender that records each push and answers per token: "ok" unless `results` says otherwise
 * ("throw" breaks the PushSender contract on purpose). `during` runs while the push is in flight.
 */
class FakeSender implements PushSender {
  readonly sent: { token: string; msg: PushMessage }[] = [];

  constructor(
    private readonly results: Record<string, SendResult | "throw"> = {},
    private readonly during?: (token: string) => Promise<void>,
  ) {}

  async send(token: string, msg: PushMessage): Promise<SendResult> {
    this.sent.push({ token, msg });
    await this.during?.(token);
    const result = this.results[token] ?? "ok";
    if (result === "throw") throw new Error("a sender bug");
    return result;
  }
}

/** Runs fn with console.error captured instead of printed. */
async function captureErrors<T>(fn: () => Promise<T>): Promise<{ result: T; logged: string }> {
  const original = console.error;
  const lines: string[] = [];
  console.error = (...args: unknown[]) => void lines.push(args.map(String).join(" "));
  try {
    return { result: await fn(), logged: lines.join("\n") };
  } finally {
    console.error = original;
  }
}

// ---------------------------------------------------------------------------------------------
// FCM fixtures: a throwaway service account and a fake Google behind the mocked fetchFn.

const PROJECT = "demo-project";
const NOW = new Date("2026-11-28T04:30:00.000Z");
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const SEND_URL = `https://fcm.googleapis.com/v1/projects/${PROJECT}/messages:send`;
const CLIENT_EMAIL = "fcm-sender@demo-project.example";
const FCM_ERROR = "type.googleapis.com/google.firebase.fcm.v1.FcmError";
const BAD_REQUEST = "type.googleapis.com/google.rpc.BadRequest";
const PHONE_TOKEN = "fcm-token-of-a-test-phone";
const MSG: PushMessage = {
  title: "Co-helper: Asha",
  body: "Missed medicine: Sugar ki dawai",
  channel: "alerts",
  data: { kind: "reminder_missed", seq: "4", family_id: FAMILY.id, dashboard_url: `${DASH}/?key=view-key-for-tests` },
};

let keyPair: Promise<{ pem: string; publicKey: CryptoKey }> | undefined;

/**
 * A throwaway RSA key, made once per test run: its PKCS8 PEM goes into the fake service account,
 * and its public key verifies the JWT.
 */
function throwawayKey(): Promise<{ pem: string; publicKey: CryptoKey }> {
  keyPair ??= (async () => {
    const pair = await crypto.subtle.generateKey(
      { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
      true,
      ["sign", "verify"],
    );
    const der = new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey));
    const lines = btoa(String.fromCharCode(...der)).match(/.{1,64}/g) ?? [];
    return {
      pem: `-----BEGIN PRIVATE KEY-----\n${lines.join("\n")}\n-----END PRIVATE KEY-----\n`,
      publicKey: pair.publicKey,
    };
  })();
  return keyPair;
}

/** FCM_SERVICE_ACCOUNT_JSON around the throwaway key; `over` replaces fields (undefined drops one). */
async function serviceAccountJson(over: Record<string, unknown> = {}): Promise<string> {
  return JSON.stringify({
    type: "service_account",
    project_id: PROJECT,
    private_key_id: "throwaway-key-id",
    private_key: (await throwawayKey()).pem,
    client_email: CLIENT_EMAIL,
    token_uri: TOKEN_URL,
    ...over,
  });
}

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

/** A failed send as FCM HTTP v1 reports it (a google.rpc.Status). */
function fcmError(code: number, status: string, message: string, details: unknown[] = []): Response {
  return jsonResponse(code, { error: { code, message, status, details } });
}

interface Seen {
  url: string;
  method: string;
  headers: Headers;
  body: string;
}

/**
 * Google behind a mocked fetchFn. The token endpoint answers with `token` (by default `issue`:
 * test-access-token-1, -2, ...), and the FCM endpoint with `send` (by default 200). Every request
 * is recorded in `seen`.
 */
class FakeGoogle {
  readonly seen: Seen[] = [];
  issued = 0;
  readonly issue = (): Response =>
    jsonResponse(200, { access_token: `test-access-token-${++this.issued}`, expires_in: 3599, token_type: "Bearer" });
  token: () => Response = this.issue;
  send: () => Response = () => jsonResponse(200, { name: `projects/${PROJECT}/messages/0:1` });

  readonly fetchFn: typeof fetch = async (input, init) => {
    const req = new Request(input, init);
    const seen = { url: req.url, method: req.method, headers: req.headers, body: await req.text() };
    this.seen.push(seen);
    if (seen.url === TOKEN_URL) return this.token();
    if (seen.url === SEND_URL) return this.send();
    return jsonResponse(500, { error: `unexpected URL in a test: ${seen.url}` });
  };

  tokenCalls(): Seen[] {
    return this.seen.filter((s) => s.url === TOKEN_URL);
  }

  sends(): Seen[] {
    return this.seen.filter((s) => s.url === SEND_URL);
  }
}

async function fcmSender(google: FakeGoogle, now: () => Date = () => NOW): Promise<FcmSender> {
  return new FcmSender(PROJECT, await serviceAccountJson(), google.fetchFn, now);
}

/** What the logs must never contain: a phone's token, an access token, the JWT or the key. */
function assertNoSecrets(logged: string): void {
  for (const secret of [PHONE_TOKEN, "test-access-token", "eyJ", "PRIVATE KEY"]) {
    assert(!logged.includes(secret), `the log contains ${secret}: ${logged}`);
  }
}

// ---------------------------------------------------------------------------------------------
// The card's tests (CH-35 step 1).

Deno.test("formatAlert builds the alert message", () => {
  const m = formatAlert(
    FAMILY,
    row({ summary_en: "Missed medicine: BP ki dawai", summary_parent: "दवाई नहीं ली" }),
    "https://dash.example.com",
  );
  assertEquals(m.title, "Co-helper: Asha");
  assertEquals(m.channel, "alerts");
  assertStringIncludes(m.data.dashboard_url, "https://dash.example.com/?key=");
});

Deno.test("the alerter sends to every member with a token", async () => {
  const { repo, family } = await familyWith(["f1", null, "f2"]);
  const sender = new FakeSender();
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), true);
  assertEquals(sender.sent.map((s) => s.token), ["f1", "f2"]);
  for (const s of sender.sent) assertEquals(s.msg, formatAlert(family, row(), DASH));
});

Deno.test("an unregistered token is cleared", async () => {
  const { repo, family } = await familyWith(["f1", "f2"]);
  const sender = new FakeSender({ f1: "unregistered" });
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), true);
  assertEquals(await tokensOf(repo, family.id), [null, "f2"]);
});

Deno.test("the alerter returns false with no members", async () => {
  const { repo, family } = await familyWith([]);
  const sender = new FakeSender();
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), false);
  assertEquals(sender.sent, []);
});

Deno.test("fcm sender exchanges the JWT once and reuses the token", async () => {
  const google = new FakeGoogle();
  const sender = await fcmSender(google);
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "ok");
  assertEquals(await sender.send("fcm-token-of-another-phone", MSG), "ok");
  assertEquals(google.tokenCalls().length, 1);
  assertEquals(google.sends().map((s) => s.headers.get("authorization")), [
    "Bearer test-access-token-1",
    "Bearer test-access-token-1",
  ]);
});

Deno.test("fcm sender maps 404 to unregistered", async () => {
  const google = new FakeGoogle();
  const sender = await fcmSender(google);
  google.send = () =>
    fcmError(404, "NOT_FOUND", "Requested entity was not found.", [{ "@type": FCM_ERROR, errorCode: "UNREGISTERED" }]);
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "unregistered");
  google.send = () => new Response(null, { status: 404 });
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "unregistered");
});

Deno.test("alerterFromEnv is a no-op without FCM settings", async () => {
  const { repo, family } = await familyWith(["f1"]);
  const settings: Record<string, string>[] = [
    {},
    { FCM_PROJECT_ID: PROJECT },
    { FCM_SERVICE_ACCOUNT_JSON: "{}" },
    { FCM_PROJECT_ID: " ", FCM_SERVICE_ACCOUNT_JSON: "" },
  ];
  for (const values of settings) {
    const alerter = alerterFromEnv(repo, envFrom(values));
    assertInstanceOf(alerter, NoopAlerter);
    assertEquals(await alerter.alert(family, row()), false);
  }
});

// ---------------------------------------------------------------------------------------------
// formatAlert, further.

Deno.test("formatAlert puts the parent's words on a new line, in quotes", () => {
  const m = formatAlert(FAMILY, row({ summary_en: "Missed medicine: BP ki dawai", summary_parent: "दवाई नहीं ली" }), DASH);
  assertEquals(m.body, 'Missed medicine: BP ki dawai\n"दवाई नहीं ली"');
});

Deno.test("formatAlert uses summary_en alone when there is no summary_parent", () => {
  for (const summary_parent of [null, "", "   "]) {
    assertEquals(formatAlert(FAMILY, row({ summary_parent }), DASH).body, "Missed medicine: Sugar ki dawai");
  }
});

Deno.test("formatAlert data holds the kind, seq, family and dashboard link, all strings", () => {
  assertEquals(formatAlert(FAMILY, row(), DASH).data, {
    kind: "reminder_missed",
    seq: "4",
    family_id: FAMILY.id,
    dashboard_url: "https://dash.example.com/?key=view-key-for-tests",
  });
});

Deno.test("formatAlert keeps the body within 300 characters without splitting one", () => {
  const en = "E".repeat(200);
  const body = formatAlert(FAMILY, row({ summary_en: en, summary_parent: "\u{1F600}".repeat(200) }), DASH).body;
  assertEquals(ALERT_BODY_MAX_CHARS, 300);
  assertEquals([...body].length, 300);
  assert(body.startsWith(`${en}\n"\u{1F600}`));
  assert(body.endsWith('…"'));
  assert(body.isWellFormed());
  const long = formatAlert(FAMILY, row({ summary_en: "E ".repeat(400) }), DASH).body;
  assert([...long].length <= 300);
  assert(long.endsWith("…"));
});

Deno.test("dashboardUrl joins the base and the view key", () => {
  assertEquals(dashboardUrl("https://dash.example.com", "k1"), "https://dash.example.com/?key=k1");
  assertEquals(dashboardUrl("https://example.com/dashboard//", "k1"), "https://example.com/dashboard/?key=k1");
  assertEquals(dashboardUrl(undefined, "k1"), "/?key=k1");
  assertEquals(dashboardUrl("", "a b"), "/?key=a%20b");
});

// ---------------------------------------------------------------------------------------------
// PushAlerter, further.

Deno.test("the alerter returns false when no member has a token", async () => {
  const { repo, family } = await familyWith([null, null]);
  const sender = new FakeSender();
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), false);
  assertEquals(sender.sent, []);
});

Deno.test("the alerter returns false when no push goes out, and clears only unregistered tokens", async () => {
  const { repo, family } = await familyWith(["f1", "f2"]);
  const sender = new FakeSender({ f1: "error", f2: "unregistered" });
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), false);
  assertEquals(await tokensOf(repo, family.id), ["f1", null]);
});

Deno.test("members sharing one token get one push, and lose it together", async () => {
  const { repo, family } = await familyWith(["f1", "f2", "f1"]);
  const sender = new FakeSender({ f1: "unregistered" });
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), true);
  assertEquals(sender.sent.map((s) => s.token), ["f1", "f2"]);
  assertEquals(await tokensOf(repo, family.id), [null, "f2", null]);
});

Deno.test("a token the member replaced while the push was in flight is kept", async () => {
  const { repo, family, memberIds } = await familyWith(["f1"]);
  // Firebase rotated the token: the phone sent f1-new to /family-token during the push to f1.
  const sender = new FakeSender({ f1: "unregistered" }, () => repo.updateMemberFcmToken(memberIds[0], "f1-new"));
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), false);
  assertEquals(await tokensOf(repo, family.id), ["f1-new"]);
});

Deno.test("a sender that throws costs only that member's push", async () => {
  const { repo, family } = await familyWith(["f1", "f2"]);
  const sender = new FakeSender({ f1: "throw" });
  const { result, logged } = await captureErrors(() => new PushAlerter(repo, sender, DASH).alert(family, row()));
  assertEquals(result, true);
  assertEquals(await tokensOf(repo, family.id), ["f1", "f2"]);
  assertStringIncludes(logged, "a sender bug");
});

Deno.test("the alerter pushes only to its own family's members", async () => {
  const { repo, family } = await familyWith(["f1"]);
  await familyWith(["other-family-token"], repo);
  const sender = new FakeSender();
  assertEquals(await new PushAlerter(repo, sender, DASH).alert(family, row()), true);
  assertEquals(sender.sent.map((s) => s.token), ["f1"]);
});

// ---------------------------------------------------------------------------------------------
// FcmSender, further.

Deno.test("fcm sender signs an RS256 JWT for the service account", async () => {
  const google = new FakeGoogle();
  assertEquals(await (await fcmSender(google)).send(PHONE_TOKEN, MSG), "ok");
  const [exchange] = google.tokenCalls();
  assertEquals(exchange.method, "POST");
  assertStringIncludes(exchange.headers.get("content-type") ?? "", "application/x-www-form-urlencoded");
  const form = new URLSearchParams(exchange.body);
  assertEquals(form.get("grant_type"), "urn:ietf:params:oauth:grant-type:jwt-bearer");
  const { payload, protectedHeader } = await jwtVerify(form.get("assertion") ?? "", (await throwawayKey()).publicKey, {
    algorithms: ["RS256"],
    issuer: CLIENT_EMAIL,
    subject: CLIENT_EMAIL,
    audience: TOKEN_URL,
    currentDate: NOW,
  });
  assertEquals(protectedHeader.alg, "RS256");
  assertEquals(protectedHeader.kid, "throwaway-key-id");
  assertEquals(payload.scope, "https://www.googleapis.com/auth/firebase.messaging");
  const iat = NOW.getTime() / 1000;
  assertEquals([payload.iat, payload.exp], [iat, iat + 3600]);
});

Deno.test("fcm sender posts the HTTP v1 message", async () => {
  const google = new FakeGoogle();
  assertEquals(await (await fcmSender(google)).send(PHONE_TOKEN, MSG), "ok");
  const [send] = google.sends();
  assertEquals(send.method, "POST");
  assertEquals(send.headers.get("authorization"), "Bearer test-access-token-1");
  assertStringIncludes(send.headers.get("content-type") ?? "", "application/json");
  assertEquals(JSON.parse(send.body), {
    message: {
      token: PHONE_TOKEN,
      notification: { title: MSG.title, body: MSG.body },
      data: MSG.data,
      android: { priority: "HIGH", notification: { channel_id: "alerts" } },
    },
  });
});

Deno.test("fcm sender sends every data value as a string", async () => {
  const google = new FakeGoogle();
  const loose = { ...MSG, channel: "digest", data: { seq: 4, rehearsal: true } } as unknown as PushMessage;
  assertEquals(await (await fcmSender(google)).send(PHONE_TOKEN, loose), "ok");
  const { message } = JSON.parse(google.sends()[0].body);
  assertEquals(message.data, { seq: "4", rehearsal: "true" });
  assertEquals(message.android.notification.channel_id, "digest");
});

Deno.test("fcm sender gets a new token five minutes before the old one expires", async () => {
  const google = new FakeGoogle();
  let now = NOW;
  const sender = await fcmSender(google, () => now);
  const at = (seconds: number) => new Date(NOW.getTime() + seconds * 1000);
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "ok");
  now = at(3599 - 301); // the token expires at NOW + 3599 s: still more than 5 minutes left
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "ok");
  assertEquals(google.tokenCalls().length, 1);
  now = at(3599 - 299); // inside the last 5 minutes
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "ok");
  assertEquals(google.tokenCalls().length, 2);
  assertEquals(google.sends().map((s) => s.headers.get("authorization")), [
    "Bearer test-access-token-1",
    "Bearer test-access-token-1",
    "Bearer test-access-token-2",
  ]);
});

Deno.test("concurrent sends share one token exchange", async () => {
  const google = new FakeGoogle();
  const sender = await fcmSender(google);
  const results = await Promise.all(["t1", "t2", "t3"].map((t) => sender.send(t, MSG)));
  assertEquals(results, ["ok", "ok", "ok"]);
  assertEquals(google.tokenCalls().length, 1);
});

Deno.test("fcm sender maps a 400 about the token to unregistered", async () => {
  const cases: [string, () => Response][] = [
    ["an invalid token", () =>
      fcmError(400, "INVALID_ARGUMENT", "The registration token is not a valid FCM registration token", [
        { "@type": FCM_ERROR, errorCode: "INVALID_ARGUMENT" },
      ])],
    ["a field violation on message.token", () =>
      fcmError(400, "INVALID_ARGUMENT", "Request contains an invalid argument.", [
        { "@type": BAD_REQUEST, fieldViolations: [{ field: "message.token", description: "Invalid registration token" }] },
      ])],
    ["the UNREGISTERED error code", () =>
      fcmError(400, "INVALID_ARGUMENT", "Requested entity was not found.", [
        { "@type": FCM_ERROR, errorCode: "UNREGISTERED" },
      ])],
    ["the UNREGISTERED status", () => fcmError(400, "UNREGISTERED", "Requested entity was not found.")],
  ];
  for (const [name, reply] of cases) {
    const google = new FakeGoogle();
    google.send = reply;
    assertEquals(await (await fcmSender(google)).send(PHONE_TOKEN, MSG), "unregistered", name);
  }
});

Deno.test("fcm sender reports any other failure as error, logged and never thrown", async () => {
  const cases: [string, () => Response][] = [
    ["a 400 about the data", () =>
      fcmError(400, "INVALID_ARGUMENT", "Invalid value at 'message.data[0].value'", [
        { "@type": BAD_REQUEST, fieldViolations: [{ field: "message.data[0].value", description: "Invalid value" }] },
      ])],
    ["a sender mismatch", () =>
      fcmError(403, "PERMISSION_DENIED", "SenderId mismatch", [{ "@type": FCM_ERROR, errorCode: "SENDER_ID_MISMATCH" }])],
    ["a quota error", () =>
      fcmError(429, "RESOURCE_EXHAUSTED", "Quota exceeded.", [{ "@type": FCM_ERROR, errorCode: "QUOTA_EXCEEDED" }])],
    ["an outage", () => fcmError(503, "UNAVAILABLE", "The service is currently unavailable.")],
    ["a body that is not JSON", () => new Response("<html>bad gateway</html>", { status: 502 })],
    ["a dropped connection", () => {
      throw new TypeError("error sending request: connection reset");
    }],
  ];
  for (const [name, reply] of cases) {
    const google = new FakeGoogle();
    google.send = reply;
    const sender = await fcmSender(google);
    const { result, logged } = await captureErrors(() => sender.send(PHONE_TOKEN, MSG));
    assertEquals(result, "error", name);
    assert(logged.length > 0, `${name}: nothing was logged`);
    assertNoSecrets(logged);
  }
});

Deno.test("fcm sender reports a failed token exchange as error and tries again next time", async () => {
  const google = new FakeGoogle();
  google.token = () => jsonResponse(400, { error: "invalid_grant", error_description: "Invalid JWT Signature." });
  const sender = await fcmSender(google);
  const first = await captureErrors(() => sender.send(PHONE_TOKEN, MSG));
  assertEquals(first.result, "error");
  assertStringIncludes(first.logged, "invalid_grant");
  assertNoSecrets(first.logged);
  assertEquals(google.sends(), []);
  google.token = () => jsonResponse(200, { token_type: "Bearer" });
  assertEquals((await captureErrors(() => sender.send(PHONE_TOKEN, MSG))).result, "error");
  google.token = google.issue;
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "ok");
  assertEquals(google.tokenCalls().length, 3);
});

Deno.test("fcm sender drops an access token that FCM rejects with 401", async () => {
  const google = new FakeGoogle();
  const sender = await fcmSender(google);
  google.send = () => fcmError(401, "UNAUTHENTICATED", "Request had invalid authentication credentials.");
  assertEquals((await captureErrors(() => sender.send(PHONE_TOKEN, MSG))).result, "error");
  google.send = () => jsonResponse(200, { name: `projects/${PROJECT}/messages/0:2` });
  assertEquals(await sender.send(PHONE_TOKEN, MSG), "ok");
  assertEquals(google.tokenCalls().length, 2);
  assertEquals(google.sends()[1].headers.get("authorization"), "Bearer test-access-token-2");
});

Deno.test("fcm sender reports a bad service account as error without calling Google", async () => {
  const cases: [string, string][] = [
    ["not JSON", "{not json"],
    ["an empty object", "{}"],
    ["no private key", await serviceAccountJson({ private_key: undefined })],
    ["no client email", await serviceAccountJson({ client_email: undefined })],
    ["a private key that is not PEM", await serviceAccountJson({ private_key: "not a key" })],
  ];
  for (const [name, json] of cases) {
    const google = new FakeGoogle();
    const sender = new FcmSender(PROJECT, json, google.fetchFn, () => NOW);
    const { result, logged } = await captureErrors(() => sender.send(PHONE_TOKEN, MSG));
    assertEquals(result, "error", name);
    assertEquals(google.seen, [], name);
    assertNoSecrets(logged);
  }
});

// ---------------------------------------------------------------------------------------------
// alerterFromEnv, further.

Deno.test("alerterFromEnv pushes through FCM when both settings are set", async () => {
  const { repo, family } = await familyWith([PHONE_TOKEN]);
  const google = new FakeGoogle();
  // alerterFromEnv's FcmSender calls the global fetch: point it at the fake, so this stays offline.
  const global = globalThis as unknown as { fetch: typeof fetch };
  const realFetch = global.fetch;
  global.fetch = google.fetchFn;
  try {
    const alerter = alerterFromEnv(
      repo,
      envFrom({ FCM_PROJECT_ID: PROJECT, FCM_SERVICE_ACCOUNT_JSON: await serviceAccountJson(), DASHBOARD_BASE_URL: DASH }),
    );
    assertInstanceOf(alerter, PushAlerter);
    assertEquals(await alerter.alert(family, row()), true);
  } finally {
    global.fetch = realFetch;
  }
  assertEquals(google.tokenCalls().length, 1);
  const { message } = JSON.parse(google.sends()[0].body);
  assertEquals(message.token, PHONE_TOKEN);
  assertEquals(message.notification.title, "Co-helper: Asha");
  assertEquals(message.data.dashboard_url, `${DASH}/?key=${family.view_key}`);
});
