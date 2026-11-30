// Co-helper contracts v1 as TypeScript types (plan > Contracts v1).
//
// The JSON Schemas in ../schemas/ are the source of truth. These types mirror them under the plan's
// names, and schemas_test.ts fails if a constant below drifts from its schema.
//
// Portable on purpose: no imports, no enums or namespaces, and no Deno, Node or browser APIs.
// CH-03 copies this file into supabase/functions/_shared/contracts/, and the dashboard (CH-40)
// imports it in a Vite build. The hash chain's HashInput type lives in hash.ts.
//
// Numbers: fields marked "integer" are JSON integers, written without a decimal point. Every other
// number (confidence, lat, lng, speed, qty) is a double.
// Timestamps: RFC 3339 date-times with seconds and an offset, such as "2026-11-28T10:00:00+05:30"
// or "2026-11-28T04:30:00.000Z". A value without seconds ("2026-11-28T10:00+05:30") is rejected.
// Lengths in "chars" count Unicode code points, as JSON Schema's maxLength does ([...s].length).
// Nullable fields are always present: send null, never leave the key out.

// ---------------------------------------------------------------------------------------------
// Shared types

export const LANGS = ["hi", "en", "bn", "ta", "te", "mr", "gu", "kn", "ml", "pa", "or"] as const;
/** A reply language. Any other language falls back to the home language. */
export type Lang = (typeof LANGS)[number];

export const CATEGORIES = ["ride_request", "order", "booking", "form_submit", "message_send", "call"] as const;
/** A consequential step. Each one needs two "yes" answers. */
export type Category = (typeof CATEGORIES)[number];

export const INTENTS = [
  "ride",
  "grocery",
  "route",
  "form",
  "scam_check",
  "reminder_ack",
  "stop",
  "smalltalk",
  "refuse_payment",
  "unknown",
] as const;
export type Intent = (typeof INTENTS)[number];

export const EVENT_KINDS = [
  "task_started",
  "task_step",
  "confirmation_asked",
  "confirmation_given",
  "confirmation_denied",
  "action_blocked",
  "task_done",
  "task_failed",
  "task_stopped",
  "reminder_fired",
  "reminder_taken",
  "reminder_missed",
  "scam_flagged",
  "setup_changed",
] as const;
export type EventKind = (typeof EVENT_KINDS)[number];

export const RISKS = ["none", "low", "high"] as const;
/** Family phones get a push notification only for "high" (plan > Decisions 9). */
export type Risk = (typeof RISKS)[number];

export interface SavedPlace {
  label: string;
  address: string;
  lat: number; // double, -90 to 90
  lng: number; // double, -180 to 180
}

/** The family as family-feed and family-join return it. */
export interface FamilyInfo {
  id: string;
  parent_name: string;
  home_language: Lang;
}

export const SPEECH_PROVIDERS = ["elevenlabs", "sarvam"] as const;
export type SpeechProvider = (typeof SPEECH_PROVIDERS)[number];

// ---------------------------------------------------------------------------------------------
// Screen snapshot and agent actions

export interface ScreenNode {
  id: number; // integer: index within this snapshot only, 0 to n-1 in depth-first order
  parent: number | null; // integer: id of the nearest kept ancestor, null at the top
  text: string; // "" when absent, and always "" for a sensitive node
  desc: string; // "" when absent
  res_id: string; // "" when absent
  cls: string; // "" when absent
  bounds: [number, number, number, number]; // integers: left, top, right, bottom in px
  clickable: boolean;
  editable: boolean;
  scrollable: boolean;
  checked: boolean | null; // null when the view is not checkable
  selected: boolean;
  enabled: boolean;
  sensitive: boolean; // password field or accessibility-data-sensitive view
}

export interface ScreenSnapshot {
  package: string;
  captured_at: string; // RFC 3339
  width: number; // integer px
  height: number; // integer px
  nodes: ScreenNode[];
  screenshot_b64: string | null;
}

export const SCROLL_DIRECTIONS = ["up", "down", "left", "right"] as const;
export type ScrollDirection = (typeof SCROLL_DIRECTIONS)[number];

export type AgentAction =
  | { type: "tap"; node: number } // node: integer id in the current snapshot
  | { type: "tap_xy"; x: number; y: number } // integers, >= 0
  | { type: "type"; node: number; text: string; submit: boolean }
  | { type: "scroll"; direction: ScrollDirection; node: number | null }
  | { type: "back" }
  | { type: "home" }
  | { type: "open_app"; package: string }
  | { type: "open_url"; url: string }
  | { type: "wait"; ms: number } // integer, 100 to 5000
  | { type: "ask_user"; question: string } // in the reply language
  | { type: "confirm_consequential"; category: Category; summary: string; amount_inr: number | null } // integer rupees
  | { type: "done"; success: boolean; result: string };

export type AgentActionType = AgentAction["type"];
export const AGENT_ACTION_TYPES = [
  "tap",
  "tap_xy",
  "type",
  "scroll",
  "back",
  "home",
  "open_app",
  "open_url",
  "wait",
  "ask_user",
  "confirm_consequential",
  "done",
] as const satisfies readonly AgentActionType[];

// ---------------------------------------------------------------------------------------------
// /stt and /tts

export interface SttRequest {
  audio_b64: string; // base64 of a 16 kHz WAV, at most LIMITS.sttAudioB64MaxChars
  mime: "audio/wav";
  hint_language: Lang | null; // null lets the provider detect the language
}
export interface SttResponse {
  text: string;
  language: Lang | null; // null when the speech is not in one of LANGS
  raw_language: string | null; // the provider's own code, such as "hin"
  confidence: number; // double, 0 to 1
  provider: SpeechProvider;
}

export interface TtsRequest {
  text: string; // 1 to 600 chars
  language: Lang;
  speed: number; // double, 0.7 to 1.2
}
export interface TtsResponse {
  audio_b64: string;
  mime: "audio/mpeg" | "audio/wav";
  provider: SpeechProvider;
}

// ---------------------------------------------------------------------------------------------
// /understand

export const UNDERSTAND_MODES = ["normal", "scam_check"] as const;
export type UnderstandMode = (typeof UNDERSTAND_MODES)[number];

export interface UnderstandContext {
  installed_apps: string[]; // package names from the allowlist that are installed
  saved_places: SavedPlace[];
  now: string; // RFC 3339 with the phone's offset, such as 2026-11-28T10:00:00+05:30
  pending_question: string | null; // the clarifying question this transcript answers
  mode: UnderstandMode;
}
export interface UnderstandRequest {
  transcript: string; // may be blank; the server answers that without the model
  reply_language: Lang; // decided on the phone by LanguagePolicy
  context: UnderstandContext;
}
export interface UnderstandResponse {
  intent: Intent;
  slots: Record<string, unknown>; // shape depends on intent: see SlotsByIntent
  reply_language: Lang; // always equals the request's reply_language
  say: string; // what to speak now, in reply_language, at most 25 words (prompt-enforced)
  needs_confirmation: boolean; // true when `say` is a read-back that needs yes/no
  clarifying_question: string | null; // at most one; when set, `say` is ignored
}

// Slot shapes by intent (plan > Contracts v1 > Slot shapes by intent).

export const RIDE_TYPES = ["auto", "car", "any"] as const;
export type RideType = (typeof RIDE_TYPES)[number];
export const GROCERY_APPS = ["blinkit", "zepto", "any"] as const;
export type GroceryApp = (typeof GROCERY_APPS)[number];
export const ROUTE_MODES = ["transit", "driving", "walking"] as const;
export type RouteMode = (typeof ROUTE_MODES)[number];
export const SCAM_VERDICTS = ["likely_scam", "suspicious", "looks_safe"] as const;
export type ScamVerdict = (typeof SCAM_VERDICTS)[number];

export interface RideSlots {
  place_label: string | null; // one of the saved place labels, or null
  destination_query: string; // the destination in the user's words when no saved place matches
  ride_type: RideType;
}
export interface GroceryItem {
  name: string; // in English, as grocery apps list it
  qty: number; // double, > 0
  unit: string | null;
}
export interface GrocerySlots {
  items: GroceryItem[];
  app: GroceryApp;
}
export interface RouteSlots {
  from_query: string | null; // null means the current location
  to_query: string;
  mode: RouteMode;
}
export interface FormSlots {
  url: string | null;
}
export interface ScamSlots {
  verdict: ScamVerdict;
  reasons: string[]; // short, in English
}
export interface ReminderAckSlots {
  taken: boolean;
}
/** stop, smalltalk, refuse_payment and unknown carry no slots: {}. */
export type EmptySlots = Record<string, never>;

/** The slots each intent carries in UnderstandResponse.slots. */
export interface SlotsByIntent {
  ride: RideSlots;
  grocery: GrocerySlots;
  route: RouteSlots;
  form: FormSlots;
  scam_check: ScamSlots;
  reminder_ack: ReminderAckSlots;
  stop: EmptySlots;
  smalltalk: EmptySlots;
  refuse_payment: EmptySlots;
  unknown: EmptySlots;
}

// ---------------------------------------------------------------------------------------------
// /agent-step

export const STEP_OUTCOMES = ["ok", "failed", "blocked", "denied"] as const;
/** The outcome recorded in the agent's history (narrower than the Kotlin StepOutcome enum). */
export type StepHistoryOutcome = (typeof STEP_OUTCOMES)[number];

export interface StepHistoryItem {
  action: AgentAction;
  outcome: StepHistoryOutcome;
  note: string | null; // for ask_user, the user's answer
}
export interface AgentStepRequest {
  task_id: string;
  goal: string; // one English sentence from GoalWriter (CH-17)
  intent: Intent;
  slots: Record<string, unknown>;
  reply_language: Lang;
  step_index: number; // integer, >= 0
  snapshot: ScreenSnapshot;
  history: StepHistoryItem[];
  confirmations_granted: Category[]; // no duplicates
}
export interface AgentStepResponse {
  action: AgentAction;
  narration: string; // reply_language, at most 80 chars (may be "")
  thought: string; // English, at most 200 chars
}

// ---------------------------------------------------------------------------------------------
// /log-action

export interface LogEvent {
  event_id: string; // UUID made on the phone; retries reuse it
  task_id: string | null;
  kind: EventKind;
  risk: Risk;
  summary_en: string; // at most 200 chars
  summary_parent: string | null; // the same event in the parent's language
  parent_language: Lang;
  payload: Record<string, unknown>; // see plan > Contracts v1 > Log payload conventions
  client_ts: string; // RFC 3339
}
export interface LogActionResponse {
  seq: number; // integer, >= 1
  hash: string; // 64 lowercase hex characters
  alerted: boolean;
  duplicate: boolean;
}

// ---------------------------------------------------------------------------------------------
// /pair, /family-join and /family-token

/** The characters of a pair code: no I, L, O, 0 or 1. */
export const PAIR_CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
/** PairResponse.join_link is JOIN_LINK_PREFIX followed by the pair code. */
export const JOIN_LINK_PREFIX = "cohelper://join?code=";

export interface PairRequest {
  parent_name: string; // not empty
  home_language: Lang;
  device_name: string; // not empty
}
export interface PairResponse {
  family_id: string;
  device_id: string;
  device_token: string; // send as x-device-token
  pair_code: string; // 6 characters from PAIR_CODE_ALPHABET
  join_link: string; // cohelper://join?code=<pair_code>
  dashboard_url: string; // <DASHBOARD_BASE_URL>/?key=<view_key>
}

export interface FamilyJoinRequest {
  pair_code: string; // as typed: lower case, spaces and dashes are allowed; the server normalizes
  display_name: string; // not empty
  fcm_token: string | null; // null when Firebase is not set up on this phone
}
export interface FamilyJoinResponse {
  member_id: string;
  member_token: string; // send as x-member-token
  family: FamilyInfo;
  dashboard_url: string;
}
/** Sent when Firebase rotates the token. */
export interface FamilyTokenRequest {
  fcm_token: string; // not empty
}
export interface FamilyTokenResponse {
  ok: true;
}

// ---------------------------------------------------------------------------------------------
// /family-feed

export interface ActionRow extends LogEvent {
  seq: number; // integer, >= 1
  server_ts: string; // RFC 3339, set by log-action
  prev_hash: string; // 64 lowercase hex; GENESIS_HASH (hash.ts) for seq 1
  hash: string; // 64 lowercase hex
}
export interface FamilyFeedResponse {
  family: FamilyInfo;
  events: ActionRow[]; // seq > after_seq, ascending, at most 200
  last_seen: string | null; // RFC 3339: the last request from the parent's phone
}

// ---------------------------------------------------------------------------------------------
// /daily-digest (called by pg_cron, not by the app)

export type DailyDigestRequest = Record<string, never>;
export interface DailyDigestResponse {
  sent: number; // integer, >= 0
}

// ---------------------------------------------------------------------------------------------
// Errors

export const ERROR_CODES = [
  "bad_request",
  "unauthorized",
  "not_found",
  "provider_error",
  "rate_limited",
  "internal",
] as const;
export type ErrorCode = (typeof ERROR_CODES)[number];

export interface ErrorBody {
  error: { code: ErrorCode; message: string };
}

// ---------------------------------------------------------------------------------------------
// Limits the schemas enforce, for code that must stay inside them (for example, truncating
// narration or summary_en before sending). schemas_test.ts checks each against its schema.

export const LIMITS = {
  sttAudioMaxBytes: 1500000, // decoded audio; /stt answers 400 audio_too_large above this
  sttAudioB64MaxChars: 2000000, // the same limit as base64 text
  ttsTextMinChars: 1,
  ttsTextMaxChars: 600,
  ttsSpeedMin: 0.7,
  ttsSpeedMax: 1.2,
  waitMsMin: 100,
  waitMsMax: 5000,
  narrationMaxChars: 80,
  thoughtMaxChars: 200,
  summaryEnMaxChars: 200,
  feedMaxEvents: 200,
} as const;
