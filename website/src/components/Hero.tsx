import { useEffect, useState } from "react";
import { hero, links, site } from "../content";

// The chat on the right plays one beat at a time: her ask, the read-back, her "yes", the result.
const BEATS = 4;
const BEAT_MS = 1500;

function reducedMotion() {
  return typeof window !== "undefined" && window.matchMedia?.("(prefers-reduced-motion: reduce)").matches === true;
}

function HeroChat() {
  const [still] = useState(reducedMotion);
  const [shown, setShown] = useState(still ? BEATS : 0);

  useEffect(() => {
    if (shown >= BEATS) return;
    const timer = setTimeout(() => setShown((n) => n + 1), shown === 0 ? 600 : BEAT_MS);
    return () => clearTimeout(timer);
  }, [shown]);

  const on = (beat: number) => ({ "data-on": shown >= beat });

  return (
    <figure className="hero-chat" aria-label={hero.chatLabel}>
      <p className="hero-chat__bubble hero-chat__bubble--her" {...on(1)}>
        <span className="hero-chat__who">{hero.chat.parent}</span>
        <span lang="hi-Latn">{hero.chat.ask}</span>
      </p>
      <p className="hero-chat__bubble hero-chat__bubble--app" {...on(2)}>
        <span className="hero-chat__who">{hero.chat.readBack}</span>
        <span lang="hi-Latn">{hero.chat.confirm}</span>
      </p>
      <div className="hero-chat__yes" {...on(3)}>
        <span className="hero-chat__haan" lang="hi">{hero.chat.yes}</span>
        <p {...on(4)}>
          <span className="hero-chat__who">{hero.chat.parent}</span>
          {hero.chat.result}
        </p>
      </div>
      {!still && (
        <div className="hero-chat__replay">
          {shown >= BEATS && (
            <button type="button" className="hero-chat__replay-button" onClick={() => setShown(0)}>
              {hero.replay}
            </button>
          )}
        </div>
      )}
    </figure>
  );
}

export function Hero() {
  return (
    <section className="hero" aria-labelledby="hero-title">
      <div className="hero__copy">
        <p className="tag">{hero.eyebrow}</p>
        <h1 id="hero-title" className="hero__title">
          {site.name}
          <span className="visually-hidden">. {hero.headline} {hero.accent}</span>
        </h1>
        <p className="hero__meaning">
          <span className="hero__deva" lang="hi">{hero.nameHindi}</span>
          <span>{hero.meaning}</span>
        </p>
        <p className="hero__pitch">
          {hero.pitch} <em>{hero.pitchTail}</em>
        </p>
        <div className="hero__actions">
          <a className="button button--primary" href={hero.primaryHref}>
            {hero.primaryCta}
          </a>
          {links.demoVideoUrl && (
            <a className="button button--secondary" href={links.demoVideoUrl}>
              {hero.demoCta}
            </a>
          )}
        </div>
      </div>
      <div className="hero__panel panel-indigo">
        <HeroChat />
        <div className="border-band" aria-hidden="true" />
      </div>
    </section>
  );
}
