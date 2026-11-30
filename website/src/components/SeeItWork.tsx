import { useEffect, useRef, useState } from "react";
import type { KeyboardEvent } from "react";
import { flows, links, seeItWork } from "../content";
import type { Flow, PhoneLang } from "../types";
import { FlowPlayer } from "./FlowPlayer";

type Clip = (typeof seeItWork.recordings.clips)[number];

const clock = (seconds: number) => `0:${String(seconds).padStart(2, "0")}`;

function Recording({ clip }: { clip: Clip }) {
  const video = useRef<HTMLVideoElement>(null);
  const [playing, setPlaying] = useState(false);
  const [time, setTime] = useState(0);
  const [sound, setSound] = useState(false);
  const src = `${import.meta.env.BASE_URL}demo/sahay-${clip.id}`;
  const current = clip.captions.reduce((found, caption, index) => (caption.at <= time ? index : found), 0);
  const voice: { start: number; end: number; speaker: string }[] = clip.voice;
  const speaking = playing && sound ? voice.find((cue) => cue.start <= time && time < cue.end) : undefined;

  // Stop playing once the clip scrolls out of view.
  useEffect(() => {
    const element = video.current;
    if (!element || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) element.pause();
    });
    observer.observe(element);
    return () => observer.disconnect();
  }, []);

  function toggle() {
    const element = video.current!;
    if (element.paused) void element.play().catch(() => {});
    else element.pause();
  }

  // Autoplay rules keep the clip muted until someone asks for sound.
  function toggleSound() {
    const element = video.current!;
    const next = !sound;
    element.muted = !next;
    setSound(next);
    if (next && element.paused) void element.play().catch(() => {});
  }

  function seek(at: number) {
    const element = video.current!;
    element.currentTime = at;
    setTime(at);
    void element.play().catch(() => {});
  }

  return (
    <figure className="rec">
      <div className={`rec__phone ${playing ? "is-playing" : ""}`}>
        <video
          ref={video}
          src={`${src}.mp4`}
          poster={`${src}.jpg`}
          muted={!sound}
          playsInline
          loop
          preload="none"
          aria-label={clip.title}
          onPlay={() => setPlaying(true)}
          onPause={() => setPlaying(false)}
          onTimeUpdate={(event) => setTime(event.currentTarget.currentTime)}
        />
        <button type="button" className="rec__toggle" onClick={toggle} aria-label={`${playing ? seeItWork.recordings.pause : seeItWork.recordings.play}: ${clip.title}`}>
          <span className="rec__disc" aria-hidden="true"><span className={playing ? "play-symbol play-symbol--pause" : "play-symbol"} /></span>
        </button>
      </div>
      <figcaption className="rec__text">
        <h4 className="rec__title">{clip.title}</h4>
        <p className="rec__meta">{clip.duration}</p>
        {clip.hasAudio && (
          <div className="rec__sound-row">
            <button type="button" className="rec__sound" aria-pressed={sound} onClick={toggleSound}>
              <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M4 9h4l5-4v14l-5-4H4z" fill="currentColor" />
                {sound ? <path d="M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12" /> : <path d="M17 9l5 6M22 9l-5 6" />}
              </svg>
              {sound ? seeItWork.recordings.soundOff : seeItWork.recordings.soundOn}
            </button>
            {/* Always rendered (hidden when quiet) so the captions never jump when it appears. */}
            <span
              className={`rec__speaking rec__speaking--${speaking?.speaker === "Maa" ? "maa" : "sahay"}`}
              style={speaking ? undefined : { visibility: "hidden" }}
            >
              <span className="rec__bars" aria-hidden="true"><i /><i /><i /></span>
              {speaking?.speaker ?? voice[0]?.speaker} {seeItWork.recordings.speaking}
            </span>
          </div>
        )}
        <ol className="rec__captions">
          {clip.captions.map((caption, index) => (
            <li key={caption.at}>
              <button type="button" aria-current={index === current || undefined} onClick={() => seek(caption.at)}>
                <time>{clock(caption.at)}</time>
                <span>{caption.text}</span>
              </button>
            </li>
          ))}
        </ol>
      </figcaption>
    </figure>
  );
}

function youTubeId(url: string) {
  try {
    const parsed = new URL(url);
    const id = parsed.hostname.endsWith("youtu.be") ? parsed.pathname.slice(1) : parsed.searchParams.get("v") ?? parsed.pathname.split("/").pop();
    return id && /^[\w-]{11}$/.test(id) ? id : null;
  } catch {
    return null;
  }
}

function Walkthrough({ url }: { url: string }) {
  const [loaded, setLoaded] = useState(false);
  const id = youTubeId(url);
  const { heading, play, note } = seeItWork.walkthrough;
  return (
    <div className="walkthrough">
      <h3 className="demo__subhead">{heading}</h3>
      {!id ? (
        <a className="button button--secondary" href={url}>{play}</a>
      ) : loaded ? (
        <iframe
          className="walkthrough__frame"
          src={`https://www.youtube-nocookie.com/embed/${id}?autoplay=1&rel=0`}
          title={heading}
          allow="autoplay; encrypted-media; picture-in-picture"
          allowFullScreen
        />
      ) : (
        <button type="button" className="walkthrough__poster" onClick={() => setLoaded(true)}>
          <img src={`https://i.ytimg.com/vi/${id}/hqdefault.jpg`} alt="" loading="lazy" />
          <span className="walkthrough__play"><span aria-hidden="true" className="play-symbol" />{play}</span>
        </button>
      )}
      <p className="flow-note">{note}</p>
    </div>
  );
}

export function SeeItWork() {
  const [kind, setKind] = useState<Flow["kind"]>("ride");
  const [language, setLanguage] = useState<PhoneLang>("hi");
  const [started, setStarted] = useState(false);
  const ride = flows.find((item) => item.kind === "ride" && item.lang === language)!;
  const flow = kind === "ride" ? ride : flows.find((item) => item.kind === kind)!;

  function selectFlow(selected: Flow["kind"]) {
    setKind(selected);
    setStarted(true);
  }

  function handleTabs(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    const length = seeItWork.tabs.length;
    const positions: Record<string, number> = {
      ArrowLeft: (index + length - 1) % length,
      ArrowRight: (index + 1) % length,
      Home: 0,
      End: length - 1,
    };
    const next = positions[event.key];
    if (typeof next !== "number") return;
    event.preventDefault();
    selectFlow(seeItWork.tabs[next].kind);
    event.currentTarget.parentElement?.querySelectorAll<HTMLButtonElement>("[role='tab']")[next]?.focus();
  }

  return (
    <section id="see-it-work" className="section demo" aria-labelledby="see-it-work-title">
      <div className="container">
        <header id="how-it-works" className="demo__head">
          <p className="demo__kicker">{seeItWork.kicker}</p>
          <h2 id="see-it-work-title">{seeItWork.heading} <em>{seeItWork.headingAccent}</em></h2>
          <p className="lead">{seeItWork.intro}</p>
        </header>
        <div className="demo__stage">
          <p className="demo__label" id="errand-label">{seeItWork.errandLabel}</p>
          <div className="flow-tabs" role="tablist" aria-labelledby="errand-label">
            {seeItWork.tabs.map((tab, index) => (
              <button
                type="button"
                key={tab.kind}
                id={`demo-tab-${tab.kind}`}
                role="tab"
                aria-selected={kind === tab.kind}
                aria-controls={`demo-panel-${tab.kind}`}
                tabIndex={kind === tab.kind ? 0 : -1}
                className="flow-tabs__tab"
                data-sub={tab.sub}
                onClick={() => selectFlow(tab.kind)}
                onKeyDown={(event) => handleTabs(event, index)}
              >
                {tab.kind === "ride" ? ride.title : tab.label}
              </button>
            ))}
          </div>
          {seeItWork.tabs.map((tab) => (
            <div
              key={tab.kind}
              id={`demo-panel-${tab.kind}`}
              role="tabpanel"
              aria-labelledby={`demo-tab-${tab.kind}`}
              hidden={kind !== tab.kind}
              className="flow-panel"
              tabIndex={0}
            >
              {kind === tab.kind && (
                <>
                  {kind === "ride" && (
                    <fieldset className="flow-languages">
                      <legend>{seeItWork.languageLabel}</legend>
                      {seeItWork.languages.map(({ lang, label }) => (
                        <label key={lang} className="flow-languages__option">
                          <input
                            type="radio"
                            name="ride-language"
                            value={lang}
                            checked={language === lang}
                            onChange={() => { setLanguage(lang); setStarted(true); }}
                          />
                          <span lang={lang}>{label}</span>
                        </label>
                      ))}
                    </fieldset>
                  )}
                  <FlowPlayer key={flow.id} flow={flow} autoPlay={started} />
                </>
              )}
            </div>
          ))}
        </div>
        <p className="flow-note">{seeItWork.note}</p>

        <div className="demo__real">
          <h3 className="demo__subhead">{seeItWork.recordings.heading}</h3>
          <p className="demo__real-intro">{seeItWork.recordings.intro}</p>
          <div className="demo__clips">
            {seeItWork.recordings.clips.map((clip) => <Recording key={clip.id} clip={clip} />)}
          </div>
        </div>
        {links.demoVideoUrl && <Walkthrough url={links.demoVideoUrl} />}
      </div>
    </section>
  );
}
