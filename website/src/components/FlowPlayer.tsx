import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import { appPreviews, demoPlayer, families, phoneLabels, seeItWork, site } from "../content";
import type { Flow, FlowStep, PhoneLang, ScreenId, TargetId } from "../types";
import { BrandedCopy } from "./BrandedCopy";
import { FamilyNotice } from "./FamilyActivity";
import { BrandMark, FeatureIcon } from "./Icons";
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

// One shared audio element for every player, routed through an analyser so the speaking
// bubble can draw the real voice. It is created on the first click, because browsers only
// allow sound after a user gesture. jsdom and very old browsers have no Web Audio: no sound.
const voiceSupported = typeof window !== "undefined" && typeof window.AudioContext === "function";
let voice: { audio: HTMLAudioElement; analyser: AnalyserNode; context: AudioContext } | null = null;
// Remembered across flow and language switches. null until the visitor chooses.
let soundChoice: boolean | null = null;

function startVoice() {
  if (!voiceSupported) return null;
  if (!voice) {
    const audio = new Audio();
    const context = new AudioContext();
    const analyser = context.createAnalyser();
    analyser.fftSize = 128;
    context.createMediaElementSource(audio).connect(analyser);
    analyser.connect(context.destination);
    voice = { audio, analyser, context };
  }
  void voice.context.resume();
  return voice;
}

/** Parent and Sahay lines have a recorded clip; screen actions and alerts do not. */
function clipFor(flowId: string, step: FlowStep, index: number) {
  return step.speaker === "parent" || step.speaker === "cohelper"
    ? `${import.meta.env.BASE_URL}demo/voice/${flowId}-${index}.mp3`
    : null;
}

/** Live level bars from the analyser. Under reduced motion they stay still. */
function VoiceBars({ reduced }: { reduced: boolean }) {
  const bars = useRef<HTMLSpanElement>(null);
  useEffect(() => {
    const analyser = voice?.analyser;
    const element = bars.current;
    if (reduced || !analyser || !element) return;
    const data = new Uint8Array(analyser.frequencyBinCount);
    let frame = 0;
    const draw = () => {
      analyser.getByteFrequencyData(data);
      Array.from(element.children).forEach((bar, i) => {
        (bar as HTMLElement).style.setProperty("--level", (0.12 + (data[i + 1] / 255) * 0.88).toFixed(2));
      });
      frame = requestAnimationFrame(draw);
    };
    draw();
    return () => cancelAnimationFrame(frame);
  }, [reduced]);
  return (
    <span className={`voice-bars ${reduced ? "voice-bars--still" : ""}`} ref={bars}>
      {[0, 1, 2, 3, 4, 5, 6].map((i) => <span key={i} />)}
    </span>
  );
}

function SpeakerIcon() {
  return (
    <svg className="speaker-icon" viewBox="0 0 24 24" aria-hidden="true">
      <path d="M4 9h4l5-4v14l-5-4H4z" fill="currentColor" />
      <path d="M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
    </svg>
  );
}

/** Which of the five stages a step belongs to, for the stage rail (ride and grocery only). */
function stageOf(steps: FlowStep[], index: number) {
  const step = steps[index];
  if (index === steps.length - 1 || step.speaker === "family") return 4;
  if (step.speaker === "app") return 3;
  if (step.speaker === "parent") return index === 0 ? 0 : 2;
  if (!steps.slice(0, index).some((s) => s.speaker === "app")) return 1;
  return steps.slice(index + 1).some((s) => s.confirm) ? 2 : 3;
}

/** FNV-1a, enough to show how each log line chains to the one before. */
function hash(text: string) {
  let h = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 0x01000193);
  return (h >>> 0).toString(16).padStart(8, "0").slice(0, 6);
}

function logLines(steps: FlowStep[]) {
  let previous = "000000";
  let yeses = 0;
  return steps.flatMap((step) => {
    let text: string;
    if (step.confirm) text = demoPlayer.logYes.replace("{n}", String(++yeses));
    else if (step.speaker === "app" || step.speaker === "family") text = step.gloss ?? step.text;
    else return [];
    const line = { text, previous, hash: hash(previous + text) };
    previous = line.hash;
    return [line];
  });
}

function Bubble({ step, live = false, speaking = false, reduced = false }: { step: FlowStep; live?: boolean; speaking?: boolean; reduced?: boolean }) {
  return (
    <div className={`bubble bubble--${step.speaker} ${step.confirm ? "bubble--haan" : ""} ${live ? "is-live" : ""} ${speaking ? "is-speaking" : ""}`}>
      <p className="bubble__who">
        <span>{seeItWork.speakers[step.speaker]}</span>
        {speaking && (
          <span className="bubble__voice" aria-hidden="true">
            <SpeakerIcon />
            {demoPlayer.speaking}
            <VoiceBars reduced={reduced} />
          </span>
        )}
      </p>
      <p className="bubble__text" lang={step.lang}><BrandedCopy>{step.text}</BrandedCopy></p>
      {step.gloss && <p className="bubble__gloss">{step.gloss}</p>}
    </div>
  );
}

/** Reduced motion: every line at once, nothing moves. Each spoken line can still be heard on request. */
function Transcript({ flowId, steps }: { flowId: string; steps: FlowStep[] }) {
  const [speaking, setSpeaking] = useState<number | null>(null);
  useEffect(() => () => voice?.audio.pause(), []);

  function listen(index: number, clip: string) {
    const started = startVoice();
    if (!started) return;
    const { audio } = started;
    audio.onplaying = () => setSpeaking(index);
    audio.onended = audio.onerror = audio.onpause = () => setSpeaking(null);
    audio.src = clip;
    audio.play().catch(() => setSpeaking(null));
  }

  return (
    <ol className="chat chat--full" aria-label={demoPlayer.transcript}>
      {steps.map((step, index) => {
        const clip = voiceSupported ? clipFor(flowId, step, index) : null;
        return (
          <li key={index}>
            <Bubble step={step} speaking={speaking === index} reduced />
            {clip && (
              <button className="flow-listen" type="button" onClick={() => listen(index, clip)}>
                <SpeakerIcon />{demoPlayer.listen}
              </button>
            )}
          </li>
        );
      })}
    </ol>
  );
}

function StageRail({ current }: { current: number }) {
  return (
    <ol className="stage-rail" aria-label={demoPlayer.stages}>
      {seeItWork.stages.map((stage, index) => (
        <li
          key={stage.label}
          className={`stage-rail__item ${index < current ? "is-done" : ""} ${index === current ? "is-current" : ""} ${index === 2 ? "stage-rail__item--haan" : ""}`}
          aria-current={index === current ? "step" : undefined}
        >
          <span className="stage-rail__mark" lang={index === 2 ? "hi" : undefined} aria-hidden="true">{stage.mark}</span>
          <span className="stage-rail__label">{stage.label}</span>
        </li>
      ))}
    </ol>
  );
}

function FamilyLog({ steps, ended }: { steps: FlowStep[]; ended: boolean }) {
  const lines = logLines(steps);
  return (
    <div className="flow-log">
      <h3 className="flow-log__title">{demoPlayer.logHeading}</h3>
      <p className="flow-log__note">{demoPlayer.logNote}</p>
      {lines.length === 0 ? (
        <p className="flow-log__empty">{demoPlayer.logEmpty}</p>
      ) : (
        <ol className="flow-log__lines">
          {lines.map((line) => (
            <li key={line.hash} className="flow-log__line">
              <span>{line.text}</span>
              <code className="flow-log__hash"><span>{line.previous}</span> {line.hash}</code>
            </li>
          ))}
        </ol>
      )}
      {ended && <p className="flow-log__checked"><span className="check-mark" aria-hidden="true" />{demoPlayer.logChecked}</p>}
    </div>
  );
}

function ScreenPreview({ screen, target, lang }: { screen: ScreenId; target?: TargetId; lang: PhoneLang }) {
  if (screen === "home") {
    return (
      <div className="phone-home">
        <p className="phone-home__brand"><BrandMark />{site.name}</p>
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

export function FlowPlayer({ flow, autoPlay = false }: { flow: Flow; autoPlay?: boolean }) {
  const reduced = useSyncExternalStore(subscribeMotion, prefersReducedMotion, () => true);
  const [index, setIndex] = useState(0);
  const [playing, setPlaying] = useState(autoPlay);
  const [sound, setSoundState] = useState(soundChoice === true);
  const [speaking, setSpeaking] = useState<number | null>(null);
  const root = useRef<HTMLDivElement>(null);
  const chat = useRef<HTMLOListElement>(null);
  const lastIndex = flow.steps.length - 1;
  const ended = index === lastIndex;
  // The last line is spoken too, so the player stays active until it has been heard.
  const active = playing;

  // Advance after the clip ends, or after a reading-time timer when there is no clip.
  useEffect(() => {
    if (reduced || !active) return;
    const step = flow.steps[index];
    const readingTime = Math.max(2_200, (step.gloss ?? step.text).length * 45 + 1_200);
    const advance = () => (index === lastIndex ? setPlaying(false) : setIndex(index + 1));
    let timer = 0;
    const wait = (ms: number) => {
      window.clearTimeout(timer);
      timer = window.setTimeout(advance, ms);
    };
    const clip = sound && voice ? clipFor(flow.id, step, index) : null;
    if (!voice || !clip) {
      wait(index === lastIndex ? 0 : readingTime);
      return () => window.clearTimeout(timer);
    }

    const { audio } = voice;
    let cancelled = false;
    audio.onplaying = () => setSpeaking(index);
    audio.onended = () => { setSpeaking(null); wait(700); };
    audio.onerror = () => { setSpeaking(null); wait(readingTime); };
    audio.onpause = null;
    audio.src = clip;
    audio.play().catch(() => { if (!cancelled) wait(readingTime); });
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
      audio.onplaying = audio.onended = audio.onerror = null;
      audio.pause();
      setSpeaking(null);
    };
  }, [active, flow.id, flow.steps, index, lastIndex, reduced, sound]);

  // Stop when the player scrolls out of view or the tab is hidden.
  useEffect(() => {
    const element = root.current;
    const stop = () => setPlaying(false);
    const onVisibility = () => { if (document.hidden) stop(); };
    document.addEventListener("visibilitychange", onVisibility);
    const observer = typeof IntersectionObserver === "function"
      ? new IntersectionObserver(([entry]) => { if (!entry.isIntersecting) stop(); })
      : null;
    if (element) observer?.observe(element);
    return () => {
      document.removeEventListener("visibilitychange", onVisibility);
      observer?.disconnect();
    };
  }, [reduced]);

  // Keep the newest line in view inside the chat box, without moving the page.
  useEffect(() => {
    const list = chat.current;
    list?.scrollTo?.({ top: list.scrollHeight, behavior: "smooth" });
  }, [index]);

  if (reduced) return <Transcript flowId={flow.id} steps={flow.steps} />;

  function setSound(on: boolean) {
    soundChoice = on;
    setSoundState(on);
    if (on) startVoice();
  }

  function togglePlaying() {
    // Pressing Play is the gesture that lets the voice start, unless sound was switched off.
    if (!active && voiceSupported && soundChoice === null) setSound(true);
    else if (!active && sound) startVoice();
    if (!active && ended) setIndex(0);
    setPlaying(!active);
  }

  function seek(next: number) {
    setPlaying(false);
    setIndex(next);
  }

  const total = flow.steps.length;
  const stepLabel = demoPlayer.step.replace("{n}", String(index + 1)).replace("{total}", String(total));
  const playLabel = active ? demoPlayer.pause : ended ? demoPlayer.replay : voiceSupported && (sound || soundChoice === null) ? demoPlayer.playSound : demoPlayer.play;
  const shown = flow.steps.slice(0, index + 1);

  return (
    <div className="flow-player" ref={root}>
      {flow.kind !== "reminder" && <StageRail current={stageOf(flow.steps, index)} />}
      <div className="flow-player__grid">
        <div className="flow-player__talk">
          <p className="flow-player__head">
            <span>{demoPlayer.conversation}</span>
            <span aria-hidden="true">{stepLabel}</span>
          </p>
          <ol className="chat" ref={chat} aria-label={demoPlayer.conversation} aria-live="polite">
            {shown.map((step, i) => <li key={i}><Bubble step={step} live={i === index} speaking={i === speaking} /></li>)}
          </ol>
          <progress className="visually-hidden" value={index + 1} max={total} aria-label={stepLabel} />
          <div className="flow-player__controls">
            <button className="flow-control" type="button" onClick={() => seek(index - 1)} disabled={index === 0} aria-label={demoPlayer.previous}><span className="flow-chevron flow-chevron--back" aria-hidden="true" /></button>
            <button className="flow-control flow-control--play" type="button" onClick={togglePlaying}>
              <span aria-hidden="true" className={active ? "play-symbol play-symbol--pause" : "play-symbol"} />
              {playLabel}
            </button>
            <button className="flow-control" type="button" onClick={() => seek(index + 1)} disabled={ended} aria-label={demoPlayer.next}><span className="flow-chevron" aria-hidden="true" /></button>
            {voiceSupported && (
              <button className={`flow-control flow-control--sound ${sound ? "is-on" : ""}`} type="button" onClick={() => setSound(!sound)}>
                <SpeakerIcon />
                {sound ? demoPlayer.soundOn : demoPlayer.soundOff}
              </button>
            )}
          </div>
          <div className="step-dots">
            {flow.steps.map((step, i) => (
              <button
                key={i}
                type="button"
                className={`step-dots__dot ${step.confirm ? "step-dots__dot--yes" : ""} ${i <= index ? "is-done" : ""}`}
                aria-label={demoPlayer.goTo.replace("{n}", String(i + 1))}
                aria-current={i === index ? "step" : undefined}
                onClick={() => seek(i)}
              />
            ))}
          </div>
        </div>
        <div className="flow-player__preview">
          <FlowPhone flow={flow} index={index} />
        </div>
        <FamilyLog steps={shown} ended={ended} />
      </div>
    </div>
  );
}
