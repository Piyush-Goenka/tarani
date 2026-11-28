import type { ReactNode } from "react";
import type { IconName } from "../types";

// Hand-drawn feature icons on a 24 by 24 grid, drawn in neel. Haldi marks a highlight or a yes;
// sindoor appears only on the money icon, where it means "blocked".
const ICONS: Record<IconName, ReactNode> = {
  language: (
    <>
      <path d="M2.75 4.75h11.5" />
      <path d="M12 4.75V20" />
      <path d="M3.6 7.9c1.5-1.1 4.4-1 4.6 1 .2 1.8-1.5 2.8-3.3 2.8" />
      <path d="M4.9 11.7c2.3 0 4 1.1 3.9 3.1-.1 2.3-3.2 3.1-5.6 1.8" />
      <path d="M4.9 11.7H12" />
      <path d="M15 20l3.25-9 3.25 9" />
      <path d="M16.2 16.9h4.1" />
    </>
  ),
  apps: (
    <>
      <rect x="3.5" y="3.5" width="6" height="6" rx="1.5" />
      <rect x="14.5" y="3.5" width="6" height="6" rx="1.5" />
      <rect x="3.5" y="14.5" width="6" height="6" rx="1.5" />
      <rect x="14.5" y="14.5" width="6" height="6" rx="1.5" />
      <circle className="icon__ring" cx="17.5" cy="17.5" r="5.25" />
    </>
  ),
  money: (
    <>
      <circle cx="12" cy="12" r="9.25" />
      <path d="M8.5 6.75h7M8.5 9.75h7" />
      <path d="M10.5 6.75c4 0 4 6 0 6H8.5l5.75 5" />
      <path className="icon__strike" d="M5.46 18.54 18.54 5.46" />
    </>
  ),
  twice: (
    <>
      <path d="M8 4h8a5.5 5.5 0 0 1 5.5 5.5v2a5.5 5.5 0 0 1-5.5 5.5h-5.25L6 20.75V16.8A5.5 5.5 0 0 1 2.5 11.5v-2A5.5 5.5 0 0 1 8 4z" />
      <circle className="icon__accent" cx="8.75" cy="10.5" r="1.75" />
      <circle className="icon__accent" cx="15.25" cy="10.5" r="1.75" />
    </>
  ),
  reminder: (
    <>
      <circle cx="12" cy="13" r="7.25" />
      <path d="M12 9.25V13l2.5 1.75" />
      <path d="M3.75 7.25a3.75 3.75 0 0 1 3.5-3.5" />
      <path d="M20.25 7.25a3.75 3.75 0 0 0-3.5-3.5" />
      <path d="M7.25 19.25 5.75 21M16.75 19.25 18.25 21" />
    </>
  ),
  scam: (
    <>
      <circle cx="10.5" cy="10.5" r="7" />
      <path d="M15.5 15.5 21 21" />
      <path d="M10.5 7v4.25" />
      <path d="M10.5 14.1v.05" />
    </>
  ),
  family: (
    <>
      <circle cx="9" cy="7.5" r="3.25" />
      <path d="M3 20.25v-1a5.25 5.25 0 0 1 5.25-5.25h1.5a5.25 5.25 0 0 1 5.25 5.25v1" />
      <circle cx="17" cy="8.5" r="2.5" />
      <path d="M16.5 14h.75a4.25 4.25 0 0 1 4.25 4.25v2" />
    </>
  ),
  log: (
    <>
      <circle cx="5.75" cy="5.5" r="1.75" />
      <circle cx="5.75" cy="12" r="1.75" />
      <circle cx="5.75" cy="18.5" r="1.75" />
      <path d="M5.75 7.25v3M5.75 13.75v3" />
      <path d="M10.5 5.5h10M10.5 12h8M10.5 18.5h9" />
    </>
  ),
};

export function FeatureIcon({ name, className = "" }: { name: IconName; className?: string }) {
  return (
    <svg
      className={`icon ${className}`.trim()}
      viewBox="0 0 24 24"
      width="40"
      height="40"
      fill="none"
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {ICONS[name]}
    </svg>
  );
}

/** The Co-helper mark: a neel speech bubble with two haldi dots (the two yeses). */
export function CoHelperMark({ className = "" }: { className?: string }) {
  return (
    <svg className={`mark ${className}`.trim()} viewBox="0 0 32 32" width="32" height="32" aria-hidden="true">
      <path className="mark__bubble" d="M10 3h12a8 8 0 0 1 8 8v4a8 8 0 0 1-8 8h-9l-6 5.5V21.6A8 8 0 0 1 2 15v-4a8 8 0 0 1 8-8z" />
      <circle className="mark__dot" cx="11.5" cy="13" r="2.75" />
      <circle className="mark__dot" cx="20.5" cy="13" r="2.75" />
    </svg>
  );
}
