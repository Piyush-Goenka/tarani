import { useEffect, useState, useSyncExternalStore } from "react";
import { appPreviews, demoPlayer, families, phoneLabels, seeItWork, site } from "../content";
import type { Flow, FlowStep, PhoneLang, ScreenId, TargetId } from "../types";
import { BrandedCopy } from "./BrandedCopy";
import { FamilyNotice } from "./FamilyPhone";
import { CoHelperMark, FeatureIcon } from "./Icons";
import { PhoneMockup } from "./PhoneMockup";

const motionPreference = "(prefers-reduced-motion: reduce)";

function subscribeMotion(onChange: () => void) {
  const preference = window.matchMedia?.(motionPreference);
  preference?.addEventListener("change", onChange);
  return () => preference?.removeEventListener("change", onChange);
}

function prefersReducedMotion() {
  return window.matchMedia?.(motionPreference)?.matches ?? false;
}

function TranscriptStep({ step }: { step: FlowStep }) {
  return (
    <div className={`transcript__step transcript__step--${step.speaker}`}>
      <p className="transcript__speaker">{seeItWork.speakers[step.speaker]}</p>
      <p lang={step.lang}><BrandedCopy>{step.text}</BrandedCopy></p>
      {step.gloss && <p className="transcript__gloss">{step.gloss}</p>}
    </div>
  );
}

function Transcript({ steps, scrollable = false }: { steps: FlowStep[]; scrollable?: boolean }) {
  return (
    <ol className="transcript__list" tabIndex={scrollable ? 0 : undefined} aria-label={demoPlayer.transcript}>
      {steps.map((step, index) => <li key={index}><TranscriptStep step={step} /></li>)}
    </ol>
  );
}

function ScreenPreview({ screen, target, lang }: { screen: ScreenId; target?: TargetId; lang: PhoneLang }) {
  if (screen === "home") {
    return (
      <div className="phone-home">
        <p className="phone-home__brand"><CoHelperMark />{site.name}</p>
        <div className={`phone-home__mic ${target === "mic" ? "is-highlighted" : ""}`}>
          <span className="phone-mic" />
        </div>
        <p className="phone-home__prompt" lang={lang}>{phoneLabels[lang].speak}</p>
      </div>
    );
  }

  if (screen === "family-alert") {
    return <div className="phone-app phone-app--alert"><p className="phone-app__title">{families.phoneHeading}</p><FamilyNotice /></div>;
  }

  const { title, detail, theme, rows, action } = appPreviews[screen];
  return (
    <div className={`phone-app phone-app--${theme}`}>
      <div className="phone-app__art" aria-hidden="true">
        {theme === "cart" && <FeatureIcon name="apps" />}
        {theme === "reminder" && <FeatureIcon name="reminder" />}
        {theme === "success" && <span className="check-mark" />}
      </div>
      <p className="phone-app__title">{title}</p>
      {detail && <p className="phone-app__detail">{detail}</p>}
      {rows.map((row) => (
        <div key={row.label} className={`phone-app__row ${row.target && row.target === target ? "is-highlighted" : ""}`}>
          <span>{row.label}</span>
          {row.value && <strong>{row.value}</strong>}
        </div>
      ))}
      {action && <div className={`phone-app__action ${action.target === target ? "is-highlighted" : ""}`}>{action.label}</div>}
    </div>
  );
}

function FlowPhone({ flow, index }: { flow: Flow; index: number }) {
  let screen: ScreenId = "home";
  let target: TargetId | undefined;
  let confirmations = 0;
  for (const step of flow.steps.slice(0, index + 1)) {
    if (step.screen) {
      screen = step.screen;
      target = undefined;
    }
    target = step.target ?? target;
    if (step.confirm) confirmations++;
  }

  const lang = flow.lang;
  const labels = phoneLabels[lang];
  const banner = labels.step.replace("{n}", String(index + 1)).replace("{total}", String(flow.steps.length));
  const step = flow.steps[index];
  const time = screen === "family-alert" ? families.phoneTime : demoPlayer.time;

  return (
    <PhoneMockup time={time} decorative>
      <div className="flow-phone">
        <div className="flow-phone__banner">
          <span lang={lang}>{banner}</span>
          <span className="flow-phone__stop" lang={lang}>{labels.stop}</span>
        </div>
        <ScreenPreview screen={screen} target={target} lang={lang} />
        <div className={`flow-phone__bubble flow-phone__bubble--${step.speaker}`}>
          <p className="flow-phone__speaker">{seeItWork.speakers[step.speaker]}</p>
          <p lang={step.lang}><BrandedCopy>{step.text}</BrandedCopy></p>
        </div>
        {flow.kind !== "reminder" && (
          <div className="flow-phone__consent" aria-label={demoPlayer.consent.replace("{n}", String(confirmations))}>
            <span className={confirmations >= 1 ? "is-filled" : ""} />
            <span className={confirmations >= 2 ? "is-filled" : ""} />
          </div>
        )}
      </div>
    </PhoneMockup>
  );
}

export function FlowPlayer({ flow, autoPlay = false, compact = false }: { flow: Flow; autoPlay?: boolean; compact?: boolean }) {
  const reduced = useSyncExternalStore(subscribeMotion, prefersReducedMotion, () => true);
  const [index, setIndex] = useState(0);
  const [playing, setPlaying] = useState(autoPlay);
  const lastIndex = flow.steps.length - 1;
  const ended = index === lastIndex;
  const active = playing && !ended;

  useEffect(() => {
    if (reduced || !active) return;
    const step = flow.steps[index];
    const readingTime = Math.max(2_200, (step.gloss ?? step.text).length * 45 + 1_200);
    const timer = window.setTimeout(() => setIndex(index + 1), readingTime);
    return () => window.clearTimeout(timer);
  }, [active, flow.steps, index, reduced]);

  if (reduced) return <Transcript steps={flow.steps} scrollable={compact} />;

  function togglePlaying() {
    if (ended) setIndex(0);
    setPlaying(!active);
  }

  function seek(next: number) {
    setPlaying(false);
    setIndex(next);
  }

  const stepLabel = demoPlayer.step.replace("{n}", String(index + 1)).replace("{total}", String(flow.steps.length));
  const playLabel = active ? demoPlayer.pause : ended ? demoPlayer.replay : demoPlayer.play;

  return (
    <div className={`flow-player ${compact ? "flow-player--compact" : ""}`}>
      <FlowPhone flow={flow} index={index} />
      <div className="flow-player__content">
        <div className="flow-player__progress">
          <progress value={index + 1} max={flow.steps.length} aria-label={stepLabel} />
          <span aria-hidden="true">{stepLabel}</span>
        </div>
        {!compact && <TranscriptStep step={flow.steps[index]} />}
        <div className="flow-player__controls">
          {!compact && <button className="flow-control" type="button" onClick={() => seek(index - 1)} disabled={index === 0} aria-label={demoPlayer.previous}><span className="flow-chevron flow-chevron--back" aria-hidden="true" /></button>}
          <button className="flow-control flow-control--play" type="button" onClick={togglePlaying}>
            <span aria-hidden="true" className={active ? "play-symbol play-symbol--pause" : "play-symbol"} />
            {playLabel}
          </button>
          {!compact && <button className="flow-control" type="button" onClick={() => seek(index + 1)} disabled={ended} aria-label={demoPlayer.next}><span className="flow-chevron" aria-hidden="true" /></button>}
        </div>
        {!compact && (
          <details className="transcript">
            <summary>{demoPlayer.transcript}</summary>
            <Transcript steps={flow.steps} />
          </details>
        )}
      </div>
    </div>
  );
}
