// Shapes for every piece of copy on the page. content.ts fills them; components only read them.
// The card's interface (CH-41) is kept as is; the optional fields below are additions the
// flow player needs (an English gloss for judges, and which simplified screen to draw).

export type Lang = "hi" | "en" | "bn" | "ta" | "te" | "mr" | "gu" | "kn" | "ml" | "pa" | "or";

/** Languages the phone mockups can speak. The ride flow plays in all four. */
export type PhoneLang = "hi" | "bn" | "ta" | "en";

export interface Source {
  title: string;
  url: string;
  year: number;
}

export interface Site {
  name: string;
  subhead: string;
  /** One sentence for the meta description and social cards. */
  description: string;
  /** Who built it, for the footer. */
  team: string;
}

export interface NavLink {
  label: string;
  href: string;
}

export interface Stat {
  value: string;
  label: string;
  source: Source;
}

export type IconName = "language" | "apps" | "money" | "twice" | "reminder" | "scam" | "family" | "log";

export interface Feature {
  icon: IconName;
  title: string;
  body: string;
}

export type Speaker = "parent" | "cohelper" | "app" | "family";

/**
 * The simplified screen drawn under Sahay's overlay. A step's `screen` stays on until a
 * later step sets another one.
 */
export type ScreenId =
  | "home"
  | "ride-list"
  | "ride-cash"
  | "ride-confirm"
  | "ride-booked"
  | "grocery-search"
  | "grocery-cart"
  | "grocery-placed"
  | "reminder"
  | "reminder-repeat"
  | "family-alert";

/** The element on the current screen that gets the turmeric highlight ring. */
export type TargetId =
  | "mic"
  | "ride-auto"
  | "ride-cash"
  | "ride-confirm"
  | "grocery-add"
  | "grocery-cod"
  | "grocery-place"
  | "reminder-taken";

export interface FlowStep {
  speaker: Speaker;
  text: string;
  lang: string;
  /** True on the parent's two yeses before the final step. */
  confirm?: boolean;
  /** Plain English meaning, shown under non-English lines for judges. */
  gloss?: string;
  screen?: ScreenId;
  target?: TargetId;
}

export interface Flow {
  id: string;
  kind: "ride" | "grocery" | "reminder";
  title: string;
  lang: PhoneLang;
  steps: FlowStep[];
}

export interface PhoneLabels {
  yes: string;
  no: string;
  stop: string;
  speak: string;
  /** "{n}" and "{total}" are replaced, for the step banner. */
  step: string;
}

export interface Comparison {
  assistant: string;
  builtFor: string;
  source: { title: string; url: string };
}

export interface Links {
  demoVideoUrl: string | null;
  dashboardDemoUrl: string | null;
}

export type Risk = "none" | "low" | "high";

export interface TimelineEvent {
  time: string;
  text: string;
  risk: Risk;
  note?: string;
}

/** Optional visuals for a stat in the numbers section (all added for the deck redesign). */
export interface StatVisual {
  /** The number counts up to `to`, shown with `prefix` and `suffix` around it. */
  count?: { to: number; prefix?: string; suffix?: string; unit?: string };
  /** "2 in 5" style: draws `total` people, `filled` of them coloured. */
  people?: { filled: number; total: number };
  /** A small bar chart, bars scaled to the largest value. */
  bars?: { label: string; value: number; text: string }[];
}
