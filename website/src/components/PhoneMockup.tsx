import type { ReactNode } from "react";

// STUB (flow agent replaces). Contract: export PhoneMockup({ children, className }).
// Draws an Android phone frame, width var(--phone-w). Purely visual: callers decide aria.
export function PhoneMockup({ children, className = "" }: { children?: ReactNode; className?: string }) {
  return (
    <div className={`phone ${className}`.trim()} style={{ width: "var(--phone-w)", aspectRatio: "9 / 19.5", borderRadius: "var(--radius-phone)", background: "var(--neel-950)", padding: 10 }}>
      <div style={{ height: "100%", borderRadius: "var(--radius-screen)", background: "var(--app-bg)", overflow: "hidden" }}>{children}</div>
    </div>
  );
}
