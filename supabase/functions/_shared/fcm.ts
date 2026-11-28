// Firebase Cloud Messaging (HTTP v1) for the family push (plan > Decisions 8). FcmSender signs a
// JWT with the service account's key, trades it for an OAuth access token, caches that token until
// 5 minutes before it expires, and posts one message per phone.
//
// It never throws: every failure is logged and reported as "error". The logs carry HTTP statuses
// and Google's error text only, never a phone's token, the access token, the JWT or the key.
import { importPKCS8, SignJWT } from "jose";
import type { PushMessage, PushSender } from "./alerter.ts";

const TOKEN_URL = "https://oauth2.googleapis.com/token";
const SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const JWT_LIFETIME_S = 3600;
/** A cached access token is replaced this long before it expires. */
const REFRESH_MARGIN_MS = 5 * 60 * 1000;
/** Each call to Google gives up after this long, so a stuck call cannot hold up log-action. */
const TIMEOUT_MS = 8000;

type SendResult = "ok" | "unregistered" | "error";

/** The fields FcmSender needs from the service-account key file. */
interface ServiceAccount {
  client_email: string;
  private_key: string;
  private_key_id: string | null;
}

/** The error body of a Google API (google.rpc.Status), as far as FcmSender reads it. */
interface GoogleError {
  message?: unknown;
  status?: unknown;
  details?: unknown;
}

interface ErrorDetail {
  errorCode?: unknown;
  fieldViolations?: unknown;
}

export class FcmSender implements PushSender {
  /** The parsed service account, or what is wrong with FCM_SERVICE_ACCOUNT_JSON. */
  private readonly account: ServiceAccount | { problem: string };
  private cached: { value: string; refreshAt: number } | undefined;
  /** The token exchange in flight, which concurrent sends share. */
  private pending: Promise<string> | undefined;

  constructor(
    private readonly projectId: string,
    serviceAccountJson: string,
    private readonly fetchFn: typeof fetch = (input, init) => fetch(input, init),
    private readonly now: () => Date = () => new Date(),
  ) {
    this.account = parseServiceAccount(serviceAccountJson);
  }

  /**
   * One push to one phone. "ok" on 200; "unregistered" when FCM says the token is gone or invalid
   * (a 404, or a 400 with UNREGISTERED or an INVALID_ARGUMENT about the token); "error" otherwise.
   */
  async send(fcmToken: string, msg: PushMessage): Promise<SendResult> {
    try {
      const accessToken = await this.accessToken();
      const url = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(this.projectId)}/messages:send`;
      const { status, body } = await this.post(url, {
        headers: { authorization: `Bearer ${accessToken}`, "content-type": "application/json" },
        body: JSON.stringify({ message: fcmMessage(fcmToken, msg) }),
      });
      if (status === 200) return "ok";
      // A rejected access token (revoked, or a clock problem) is dropped, so the next send gets a new one.
      if (status === 401) this.cached = undefined;
      if (isUnregistered(status, body)) return "unregistered";
      console.error(`fcm: send failed: ${status} ${googleError(body)}`);
      return "error";
    } catch (err) {
      console.error(`fcm: send failed: ${describe(err)}`);
      return "error";
    }
  }

  /** The cached access token while it has more than 5 minutes left, or a new one. */
  private accessToken(): Promise<string> {
    if (this.cached && this.now().getTime() < this.cached.refreshAt) return Promise.resolve(this.cached.value);
    this.pending ??= this.exchange().finally(() => {
      this.pending = undefined;
    });
    return this.pending;
  }

  /** Signs a JWT for the service account and trades it for an access token, which it caches. */
  private async exchange(): Promise<string> {
    if ("problem" in this.account) throw new Error(this.account.problem);
    const { client_email, private_key, private_key_id } = this.account;
    const issuedAt = Math.floor(this.now().getTime() / 1000);
    const key = await importPKCS8(private_key, "RS256").catch((err) => {
      throw new Error(`the private_key in FCM_SERVICE_ACCOUNT_JSON cannot be read: ${describe(err)}`);
    });
    const assertion = await new SignJWT({ scope: SCOPE })
      .setProtectedHeader({ alg: "RS256", typ: "JWT", ...(private_key_id ? { kid: private_key_id } : {}) })
      .setIssuer(client_email)
      .setSubject(client_email)
      .setAudience(TOKEN_URL)
      .setIssuedAt(issuedAt)
      .setExpirationTime(issuedAt + JWT_LIFETIME_S)
      .sign(key);
    const { status, body } = await this.post(TOKEN_URL, {
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }).toString(),
    });
    const reply = (body ?? {}) as { access_token?: unknown; expires_in?: unknown };
    if (status !== 200 || typeof reply.access_token !== "string" || reply.access_token === "") {
      throw new Error(`token exchange failed: ${status} ${googleError(body)}`);
    }
    const lifetimeS = typeof reply.expires_in === "number" && reply.expires_in > 0 ? reply.expires_in : JWT_LIFETIME_S;
    this.cached = { value: reply.access_token, refreshAt: this.now().getTime() + lifetimeS * 1000 - REFRESH_MARGIN_MS };
    return reply.access_token;
  }

  /** POSTs with a timeout and reads the reply as JSON (null when it is not JSON). */
  private async post(
    url: string,
    init: { headers: Record<string, string>; body: string },
  ): Promise<{ status: number; body: unknown }> {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(new Error(`no answer from Google in ${TIMEOUT_MS} ms`)), TIMEOUT_MS);
    try {
      const fetchFn = this.fetchFn;
      const res = await fetchFn(url, { method: "POST", ...init, signal: controller.signal });
      const text = await res.text();
      return { status: res.status, body: parseJson(text) };
    } finally {
      clearTimeout(timer);
    }
  }
}

/** The HTTP v1 message. FCM rejects data values that are not strings, so each one is converted. */
function fcmMessage(token: string, msg: PushMessage) {
  return {
    token,
    notification: { title: msg.title, body: msg.body },
    data: Object.fromEntries(Object.entries(msg.data ?? {}).map(([k, v]) => [k, String(v)])),
    android: { priority: "HIGH", notification: { channel_id: msg.channel } },
  };
}

/**
 * True when FCM rejected the phone's token itself: a 404, or a 400 that says UNREGISTERED or that
 * the registration token is invalid. Any other 400 (such as a bad data value) says nothing about
 * the token, so it must not cost the member their alerts.
 */
function isUnregistered(status: number, body: unknown): boolean {
  if (status === 404) return true;
  if (status !== 400) return false;
  const error = errorOf(body);
  if (!error) return false;
  const details = detailsOf(error);
  const codes = [error.status, ...details.map((d) => d.errorCode)];
  if (codes.includes("UNREGISTERED")) return true;
  if (!codes.includes("INVALID_ARGUMENT")) return false;
  const onTokenField = details.some((d) =>
    Array.isArray(d.fieldViolations) &&
    d.fieldViolations.some((v) => (v as { field?: unknown } | null)?.field === "message.token")
  );
  return onTokenField || /registration token/i.test(String(error.message ?? ""));
}

/** Google's own words about a failure, for the log: the OAuth error or the google.rpc.Status. */
function googleError(body: unknown): string {
  const oauth = body as { error?: unknown; error_description?: unknown } | null;
  if (typeof oauth?.error === "string") {
    return clip(`${oauth.error}: ${String(oauth.error_description ?? "")}`);
  }
  const error = errorOf(body);
  if (!error) return "(no error details)";
  const codes = detailsOf(error).map((d) => d.errorCode).filter((c) => typeof c === "string");
  return clip([error.status, ...codes, error.message].filter((s) => typeof s === "string" && s !== "").join(" "));
}

function errorOf(body: unknown): GoogleError | null {
  const error = (body as { error?: unknown } | null)?.error;
  return error !== null && typeof error === "object" ? error as GoogleError : null;
}

function detailsOf(error: GoogleError): ErrorDetail[] {
  if (!Array.isArray(error.details)) return [];
  return error.details.filter((d): d is ErrorDetail => d !== null && typeof d === "object");
}

/**
 * The fields of FCM_SERVICE_ACCOUNT_JSON, or what is wrong with it. The problem never quotes the
 * value: a JSON parse error could echo part of the private key.
 */
function parseServiceAccount(json: string): ServiceAccount | { problem: string } {
  let parsed: unknown;
  try {
    parsed = JSON.parse(json);
  } catch {
    return { problem: "FCM_SERVICE_ACCOUNT_JSON is not valid JSON" };
  }
  const a = (parsed ?? {}) as Record<string, unknown>;
  if (typeof a.client_email !== "string" || a.client_email === "") {
    return { problem: "FCM_SERVICE_ACCOUNT_JSON has no client_email" };
  }
  if (typeof a.private_key !== "string" || a.private_key === "") {
    return { problem: "FCM_SERVICE_ACCOUNT_JSON has no private_key" };
  }
  return {
    client_email: a.client_email,
    // A key pasted with escaped line breaks ("\\n") still imports.
    private_key: a.private_key.replaceAll("\\n", "\n"),
    private_key_id: typeof a.private_key_id === "string" && a.private_key_id !== "" ? a.private_key_id : null,
  };
}

function parseJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function clip(s: string, max = 300): string {
  return s.length <= max ? s : `${s.slice(0, max - 3)}...`;
}

function describe(err: unknown): string {
  return err instanceof Error ? err.message : String(err);
}
