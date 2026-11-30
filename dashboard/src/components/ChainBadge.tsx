export type BadgeState =
  | { state: "checking" }
  | { state: "intact"; checked: number }
  | { state: "changed"; atSeq: number }
  | { state: "unavailable" };

type View = { tone: "ok" | "bad" | "muted"; label: string; detail: string };

function view(s: BadgeState): View {
  switch (s.state) {
    case "intact":
      return {
        tone: "ok",
        label: "Log intact",
        detail: `All ${s.checked} ${s.checked === 1 ? "entry" : "entries"} checked in this browser`,
      };
    case "changed":
      return {
        tone: "bad",
        label: `Log changed at #${s.atSeq}`,
        detail: `Entry #${s.atSeq} was edited or removed after it was logged`,
      };
    case "unavailable":
      return { tone: "muted", label: "Log not checked", detail: "This browser cannot run the check. Open the link over HTTPS." };
    case "checking":
      return { tone: "muted", label: "Checking the log", detail: "Verifying every entry in this browser" };
  }
}

/** Whether the hash chain verified. Always words plus colour, never colour alone. */
export function ChainBadge({ state }: { state: BadgeState }) {
  const v = view(state);
  return (
    <div className={`badge badge-${v.tone}`} role="status" aria-live="polite">
      <BadgeIcon tone={v.tone} />
      <span className="badge-text">
        <strong className="badge-label">{v.label}</strong>
        <span className="badge-detail">{v.detail}</span>
      </span>
    </div>
  );
}

function BadgeIcon({ tone }: { tone: View["tone"] }) {
  return (
    <svg className="badge-icon" viewBox="0 0 24 24" width="28" height="28" aria-hidden="true" focusable="false">
      {tone === "bad" ? (
        <>
          <path d="M12 2.8 1.6 20.6h20.8L12 2.8z" fill="currentColor" />
          <path d="M12 9v5.2M12 16.9v.2" stroke="#fff" strokeWidth="2.4" strokeLinecap="round" />
        </>
      ) : (
        <>
          <path d="M12 2 4 5v6.1c0 5 3.4 9.4 8 10.9 4.6-1.5 8-5.9 8-10.9V5l-8-3z" fill="currentColor" />
          {tone === "ok" ? (
            <path d="m8.2 12.2 2.6 2.6 5-5.2" fill="none" stroke="#fff" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
          ) : (
            <path d="M8.5 12h7" stroke="#fff" strokeWidth="2.4" strokeLinecap="round" />
          )}
        </>
      )}
    </svg>
  );
}
